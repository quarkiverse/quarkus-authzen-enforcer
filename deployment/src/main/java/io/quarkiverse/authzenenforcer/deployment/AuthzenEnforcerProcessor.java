package io.quarkiverse.authzenenforcer.deployment;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.resteasy.reactive.server.mapping.URITemplate;

import io.quarkiverse.authzenenforcer.runtime.AuthZenHttpSecurityPolicy;
import io.quarkiverse.authzenenforcer.runtime.EnforcerProducer;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.GeneratedResourceBuildItem;
import io.quarkus.deployment.builditem.nativeimage.NativeImageResourceBuildItem;
import io.quarkus.resteasy.reactive.server.deployment.ResteasyReactiveDeploymentBuildItem;
import io.quarkus.resteasy.reactive.server.deployment.ResteasyReactiveResourceMethodEntriesBuildItem;
import io.quarkus.security.spi.SecurityTransformer;
import io.quarkus.security.spi.SecurityTransformerBuildItem;
import io.quarkus.vertx.http.runtime.VertxHttpBuildTimeConfig;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

class AuthzenEnforcerProcessor {

    private static final String FEATURE = "authzen-enforcer";

    // ProtectedRoutesCheck reads it at startup; it documents the format
    private static final String ROUTES_RESOURCE = "META-INF/quarkus-authzen-enforcer-routes.properties";

    private static final DotName AUTHORIZATION_POLICY = DotName.createSimple(AuthorizationPolicy.class);

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    AdditionalBeanBuildItem beans() {
        // Quarkus looks policies up by type at runtime, and the route check observes the startup, so no injection
        // point keeps the beans; the route check is package-private, as nothing else uses it
        return AdditionalBeanBuildItem.builder()
                .addBeanClasses(EnforcerProducer.class.getName(), AuthZenHttpSecurityPolicy.class.getName(),
                        "io.quarkiverse.authzenenforcer.runtime.ProtectedRoutesCheck")
                .setUnremovable()
                .build();
    }

    @BuildStep
    void oidcClientCredentials(Capabilities capabilities, BuildProducer<AdditionalBeanBuildItem> beans) {
        // Only with the OIDC client extension: the bean refers to its classes
        if (capabilities.isPresent(Capability.OIDC_CLIENT)) {
            beans.produce(AdditionalBeanBuildItem.builder()
                    .addBeanClasses("io.quarkiverse.authzenenforcer.runtime.OidcClientCredentialsFactory")
                    .setUnremovable()
                    .build());
        }
    }

    @BuildStep
    void permissionChecks(Capabilities capabilities, BuildProducer<AdditionalBeanBuildItem> beans) {
        // Only with Quarkus Security, which checks the permissions: the augmentor refers to its classes. Quarkus looks
        // augmentors up by type, so no injection point keeps it; it is package-private, as nothing else uses it
        if (capabilities.isPresent(Capability.SECURITY)) {
            beans.produce(AdditionalBeanBuildItem.builder()
                    .addBeanClasses("io.quarkiverse.authzenenforcer.runtime.PermissionCheckAugmentor")
                    .setUnremovable()
                    .build());
        }
    }

    /**
     * Finds the resource methods bound to the policy, with the route template that Quarkus REST reports for them at
     * request time, for the check at startup, when the configuration of the running application is known.
     */
    @BuildStep
    void protectedRoutes(Optional<ResteasyReactiveResourceMethodEntriesBuildItem> endpoints,
            Optional<ResteasyReactiveDeploymentBuildItem> deployment, VertxHttpBuildTimeConfig http,
            CombinedIndexBuildItem index, Optional<SecurityTransformerBuildItem> securityTransformer,
            BuildProducer<GeneratedResourceBuildItem> resources,
            BuildProducer<NativeImageResourceBuildItem> nativeResources) {
        // Without Quarkus Security, nothing binds a policy to a method
        Set<MethodInfo> bound = securityTransformer
                .map(transformer -> boundMethods(
                        SecurityTransformerBuildItem.createSecurityTransformer(index.getIndex(), transformer)))
                .orElse(Set.of());
        // As Quarkus REST builds the prefix of the matched template: the HTTP root path, then the application path
        String prefix = pathPrefix(http.rootPath())
                + deployment.map(ResteasyReactiveDeploymentBuildItem::getApplicationPath)
                        .map(AuthzenEnforcerProcessor::pathPrefix).orElse("");
        Properties routes = new Properties();
        int checked = 0;
        Set<MethodInfo> unchecked = new LinkedHashSet<>(bound);
        List<String> uncheckedEndpoints = new ArrayList<>();
        for (ResteasyReactiveResourceMethodEntriesBuildItem.Entry entry : endpoints
                .map(ResteasyReactiveResourceMethodEntriesBuildItem::getEntries).orElse(List.of())) {
            MethodInfo method = entry.getMethodInfo();
            if (!bound.contains(method)) {
                continue;
            }
            unchecked.remove(method);
            String endpoint = entry.getActualClassInfo().name() + "#" + method.name();
            String httpMethod = entry.getResourceMethod().getHttpMethod();
            String classPath = entry.getBasicResourceClassInfo().getPath();
            // A sub-resource locator, or a method of a sub-resource: the template depends on the locators of a request
            if (httpMethod == null || classPath == null) {
                uncheckedEndpoints.add(endpoint);
                continue;
            }
            routes.setProperty("route." + checked + ".endpoint", endpoint);
            routes.setProperty("route." + checked + ".method", httpMethod);
            routes.setProperty("route." + checked + ".template",
                    prefix + templatePart(classPath) + templatePart(entry.getResourceMethod().getPath()));
            checked++;
        }
        unchecked.forEach(method -> uncheckedEndpoints.add(method.declaringClass().name() + "#" + method.name()));
        for (int i = 0; i < uncheckedEndpoints.size(); i++) {
            routes.setProperty("unchecked." + i + ".endpoint", uncheckedEndpoints.get(i));
        }
        StringWriter out = new StringWriter();
        try {
            routes.store(out, null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Without the date comment that store writes, for a reproducible build; store escapes a leading # of a key
        // or value, so only comments start with one
        String content = out.toString().lines().filter(line -> !line.startsWith("#")).sorted()
                .collect(Collectors.joining("\n", "", "\n"));
        resources.produce(new GeneratedResourceBuildItem(ROUTES_RESOURCE, content.getBytes(StandardCharsets.UTF_8)));
        nativeResources.produce(new NativeImageResourceBuildItem(ROUTES_RESOURCE));
    }

    // The rule of Quarkus Security: a method-level @AuthorizationPolicy binds its method, a class-level one the methods
    // of its class that have no security annotation of their own
    private static Set<MethodInfo> boundMethods(SecurityTransformer securityTransformer) {
        Set<MethodInfo> bound = new LinkedHashSet<>();
        for (AnnotationInstance annotation : securityTransformer.getAnnotations(AUTHORIZATION_POLICY)) {
            if (!AuthZenHttpSecurityPolicy.NAME.equals(annotation.value("name").asString())) {
                continue;
            }
            if (annotation.target().kind() == AnnotationTarget.Kind.METHOD) {
                bound.add(annotation.target().asMethod());
            } else if (annotation.target().kind() == AnnotationTarget.Kind.CLASS) {
                annotation.target().asClass().methods().stream()
                        .filter(AuthzenEnforcerProcessor::isEndpointCandidate)
                        .filter(method -> !securityTransformer.hasSecurityAnnotation(method))
                        .forEach(bound::add);
            }
        }
        return bound;
    }

    // The methods that Quarkus Security takes as endpoints of a class: public instance methods, not synthetic
    private static boolean isEndpointCandidate(MethodInfo method) {
        return !method.isSynthetic() && !method.isConstructor() && Modifier.isPublic(method.flags())
                && !Modifier.isStatic(method.flags());
    }

    // As URITemplate and UriInfo.getMatchedResourceTemplate() of Quarkus REST: a leading slash, and no part for "/"
    private static String templatePart(String path) {
        if (path == null) {
            return "";
        }
        String template = new URITemplate(path, false).template;
        return template.length() > 1 ? template : "";
    }

    // As Quarkus REST sanitizes the root path and the application path of a deployment
    private static String pathPrefix(String path) {
        String prefix = path.trim();
        if (prefix.equals("/")) {
            prefix = "";
        }
        if (!prefix.startsWith("/")) {
            prefix = "/" + prefix;
        }
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix;
    }
}
