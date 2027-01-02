package io.quarkiverse.authzenenforcer.deployment;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.inject.Singleton;
import jakarta.ws.rs.core.UriInfo;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.resteasy.reactive.server.mapping.URITemplate;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.quarkiverse.authzenenforcer.runtime.AuthZenEnforcerConfig;
import io.quarkiverse.authzenenforcer.runtime.AuthZenHttpSecurityPolicy;
import io.quarkiverse.authzenenforcer.runtime.AuthZenPolicyCreator;
import io.quarkiverse.authzenenforcer.runtime.EnforcerProducer;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.GeneratedResourceBuildItem;
import io.quarkus.deployment.builditem.nativeimage.NativeImageResourceBuildItem;
import io.quarkus.deployment.metrics.MetricsCapabilityBuildItem;
import io.quarkus.resteasy.reactive.server.deployment.ResteasyReactiveDeploymentBuildItem;
import io.quarkus.resteasy.reactive.server.deployment.ResteasyReactiveResourceMethodEntriesBuildItem;
import io.quarkus.runtime.configuration.ConfigurationException;
import io.quarkus.runtime.metrics.MetricsFactory;
import io.quarkus.security.spi.SecurityTransformer;
import io.quarkus.security.spi.SecurityTransformerBuildItem;
import io.quarkus.vertx.http.runtime.VertxHttpBuildTimeConfig;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

class AuthzenEnforcerProcessor {

    private static final String FEATURE = "authzen-enforcer";

    // ProtectedRoutes reads it at startup; it documents the format
    private static final String ROUTES_RESOURCE = "META-INF/quarkus-authzen-enforcer-routes.properties";

    private static final DotName AUTHORIZATION_POLICY = DotName.createSimple(AuthorizationPolicy.class);

    // The name after authzen: is a key of quarkus.authzen-enforcer.policies, usable without quotes
    private static final Pattern POLICY_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*");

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

    @BuildStep
    void policyEnforcerConfig(Capabilities capabilities, BuildProducer<AdditionalBeanBuildItem> beans) {
        // With quarkus-keycloak-authorization, its configuration is read, and not left over from a migration
        if (capabilities.isMissing(Capability.KEYCLOAK_AUTHORIZATION)) {
            beans.produce(unremovable("io.quarkiverse.authzenenforcer.runtime.PolicyEnforcerConfigCheck"));
        }
    }

    @BuildStep
    void observability(AuthZenEnforcerBuildTimeConfig config, Capabilities capabilities,
            Optional<MetricsCapabilityBuildItem> metrics, BuildProducer<AdditionalBeanBuildItem> beans) {
        // Each bean refers to the classes of its extension; an opt-in without the extension must fail the build, not
        // do nothing
        if (config.metricsEnabled()) {
            require(metrics.map(m -> m.metricsSupported(MetricsFactory.MICROMETER)).orElse(false),
                    "metrics.enabled", "the Quarkus Micrometer extension, quarkus-micrometer");
            beans.produce(unremovable("io.quarkiverse.authzenenforcer.runtime.AuthZenMetrics"));
        }
        if (config.tracingEnabled()) {
            require(capabilities.isPresent(Capability.OPENTELEMETRY_TRACER), "tracing.enabled",
                    "the Quarkus OpenTelemetry extension, quarkus-opentelemetry, with tracing enabled");
            beans.produce(unremovable("io.quarkiverse.authzenenforcer.runtime.AuthZenTracing"));
        }
        if (config.healthEnabled()) {
            require(capabilities.isPresent(Capability.SMALLRYE_HEALTH), "health.enabled",
                    "the SmallRye Health extension, quarkus-smallrye-health");
            beans.produce(unremovable("io.quarkiverse.authzenenforcer.runtime.AuthZenReadinessCheck"));
        }
    }

    private static void require(boolean present, String setting, String extension) {
        if (!present) {
            throw new ConfigurationException("quarkus.authzen-enforcer." + setting + "=true needs " + extension);
        }
    }

    private static AdditionalBeanBuildItem unremovable(String beanClass) {
        return AdditionalBeanBuildItem.builder().addBeanClasses(beanClass).setUnremovable().build();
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
        Map<MethodInfo, String> bound = boundMethods(index, securityTransformer);
        // As Quarkus REST builds the prefix of the matched template: the HTTP root path, then the application path
        String prefix = pathPrefix(http.rootPath())
                + deployment.map(ResteasyReactiveDeploymentBuildItem::getApplicationPath)
                        .map(AuthzenEnforcerProcessor::pathPrefix).orElse("");
        Properties routes = new Properties();
        int checked = 0;
        Set<MethodInfo> unchecked = new LinkedHashSet<>(bound.keySet());
        List<MethodInfo> uncheckedEndpoints = new ArrayList<>();
        for (ResteasyReactiveResourceMethodEntriesBuildItem.Entry entry : endpoints
                .map(ResteasyReactiveResourceMethodEntriesBuildItem::getEntries).orElse(List.of())) {
            MethodInfo method = entry.getMethodInfo();
            if (!bound.containsKey(method)) {
                continue;
            }
            unchecked.remove(method);
            String endpoint = entry.getActualClassInfo().name() + "#" + method.name();
            String httpMethod = entry.getResourceMethod().getHttpMethod();
            String classPath = entry.getBasicResourceClassInfo().getPath();
            // A sub-resource locator, or a method of a sub-resource: the template depends on the locators of a request
            if (httpMethod == null || classPath == null) {
                uncheckedEndpoints.add(method);
                continue;
            }
            routes.setProperty("route." + checked + ".endpoint", endpoint);
            routes.setProperty("route." + checked + ".method", httpMethod);
            routes.setProperty("route." + checked + ".template",
                    prefix + templatePart(classPath) + templatePart(entry.getResourceMethod().getPath()));
            Set<String> variables = new TreeSet<>(variables(classPath));
            variables.addAll(variables(entry.getResourceMethod().getPath()));
            routes.setProperty("route." + checked + ".variables", String.join(",", variables));
            routes.setProperty("route." + checked + ".policy", bound.get(method));
            checked++;
        }
        uncheckedEndpoints.addAll(unchecked);
        for (int i = 0; i < uncheckedEndpoints.size(); i++) {
            MethodInfo method = uncheckedEndpoints.get(i);
            routes.setProperty("unchecked." + i + ".endpoint", method.declaringClass().name() + "#" + method.name());
            routes.setProperty("unchecked." + i + ".policy", bound.get(method));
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

    /**
     * Registers one policy for each name {@code authzen:<name>} that the application binds; it reads its explicit values
     * from the configuration when it is created.
     */
    @BuildStep
    void namedPolicies(CombinedIndexBuildItem index, Optional<SecurityTransformerBuildItem> securityTransformer,
            BuildProducer<SyntheticBeanBuildItem> beans) {
        Set<String> policies = new TreeSet<>(boundMethods(index, securityTransformer).values());
        for (String policy : policies) {
            if (!policy.startsWith(AuthZenPolicyCreator.PREFIX)) {
                continue;
            }
            beans.produce(SyntheticBeanBuildItem.configure(AuthZenHttpSecurityPolicy.class)
                    .types(HttpSecurityPolicy.class)
                    .scope(Singleton.class)
                    // One bean per name: without its own identifier, a second one would be taken for the first
                    .identifier(policy)
                    .unremovable()
                    .param(AuthZenPolicyCreator.POLICY, policy.substring(AuthZenPolicyCreator.PREFIX.length()))
                    .addInjectionPoint(ClassType.create(Enforcer.class))
                    .addInjectionPoint(ClassType.create(UriInfo.class))
                    .addInjectionPoint(ClassType.create(AuthZenEnforcerConfig.class))
                    .creator(AuthZenPolicyCreator.class)
                    .done());
        }
    }

    // Without Quarkus Security, nothing binds a policy to a method
    private static Map<MethodInfo, String> boundMethods(CombinedIndexBuildItem index,
            Optional<SecurityTransformerBuildItem> securityTransformer) {
        return securityTransformer
                .map(transformer -> boundMethods(
                        SecurityTransformerBuildItem.createSecurityTransformer(index.getIndex(), transformer)))
                .orElse(Map.of());
    }

    // The names of the path parameters of a @Path value, as Quarkus REST parses it
    private static List<String> variables(String path) {
        List<String> names = new ArrayList<>();
        if (path == null) {
            return names;
        }
        for (URITemplate.TemplateComponent component : new URITemplate(path, false).components) {
            if (component.names != null) {
                names.addAll(Arrays.asList(component.names));
            } else if (component.name != null) {
                names.add(component.name);
            }
        }
        return names;
    }

    // The rule of Quarkus Security: a method-level @AuthorizationPolicy binds its method, a class-level one the methods
    // of its class that have no security annotation of their own
    private static Map<MethodInfo, String> boundMethods(SecurityTransformer securityTransformer) {
        Map<MethodInfo, String> bound = new LinkedHashMap<>();
        for (AnnotationInstance annotation : securityTransformer.getAnnotations(AUTHORIZATION_POLICY)) {
            String policy = annotation.value("name").asString();
            if (!isOurs(policy)) {
                continue;
            }
            if (annotation.target().kind() == AnnotationTarget.Kind.METHOD) {
                bound.put(annotation.target().asMethod(), policy);
            } else if (annotation.target().kind() == AnnotationTarget.Kind.CLASS) {
                annotation.target().asClass().methods().stream()
                        .filter(AuthzenEnforcerProcessor::isEndpointCandidate)
                        .filter(method -> !securityTransformer.hasSecurityAnnotation(method))
                        .forEach(method -> bound.put(method, policy));
            }
        }
        return bound;
    }

    // authzen, or authzen:<name> with a name that can be a configuration key; any other authzen: name fails the build
    private static boolean isOurs(String policy) {
        if (AuthZenHttpSecurityPolicy.NAME.equals(policy)) {
            return true;
        }
        if (!policy.startsWith(AuthZenPolicyCreator.PREFIX)) {
            return false;
        }
        if (!POLICY_NAME.matcher(policy.substring(AuthZenPolicyCreator.PREFIX.length())).matches()) {
            throw new IllegalStateException("@AuthorizationPolicy(name = \"" + policy + "\"): the name after "
                    + AuthZenPolicyCreator.PREFIX + " must consist of letters, digits, '-' and '_', and start with a"
                    + " letter or digit");
        }
        return true;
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
