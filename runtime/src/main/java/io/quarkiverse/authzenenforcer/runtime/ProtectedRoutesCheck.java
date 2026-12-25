package io.quarkiverse.authzenenforcer.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RoutePreview;
import io.quarkus.runtime.StartupEvent;

/**
 * Checks at startup, with the configuration of the running application, the routes bound to the
 * {@value AuthZenHttpSecurityPolicy#NAME} policies.
 * <p>
 * It stops the application when a policy {@code authzen:<name>} has no values in
 * {@code quarkus.authzen-enforcer.policies.<name>}, when such values belong to no policy that the application binds,
 * and when values use a path parameter that a route bound to their policy does not have: each is a name or a parameter
 * that does not match, and the route would be asked about with what is inferred instead of what is configured. It
 * warns about each route whose requests will be denied without asking the PDP; the requests are still denied, the
 * warning only makes the route known before the first request. It also warns about each route and method whose
 * requests are let through without asking the PDP because the action mapper exempts the method, including
 * {@code HEAD} for a {@code GET} method, which Quarkus REST serves with it unless a {@code HEAD} method has the same
 * template.
 * <p>
 * The build writes the routes to {@value #RESOURCE}: for route {@code i} from 0, {@code route.i.endpoint} (the
 * resource method, as {@code Class#method}), {@code route.i.method} (the HTTP method), {@code route.i.template} (the
 * template that Quarkus REST reports at request time), {@code route.i.variables} (the names of its path parameters,
 * comma-separated) and {@code route.i.policy} (the name of the policy); for unchecked method {@code i},
 * {@code unchecked.i.endpoint} and {@code unchecked.i.policy}, a bound method whose template only a request shows,
 * such as a method of a sub-resource.
 */
@Singleton
final class ProtectedRoutesCheck {

    /** The resource that the build writes the routes to. */
    static final String RESOURCE = "META-INF/quarkus-authzen-enforcer-routes.properties";

    private static final Logger LOG = Logger.getLogger(ProtectedRoutesCheck.class);

    void check(@Observes StartupEvent event, Enforcer enforcer, AuthZenEnforcerConfig config) {
        Properties routes = load();
        Map<String, ExplicitValues> values = values(routes, config);
        Set<String> headRoutes = new HashSet<>();
        for (int i = 0; routes.containsKey("route." + i + ".endpoint"); i++) {
            if ("HEAD".equals(routes.getProperty("route." + i + ".method"))) {
                headRoutes.add(routes.getProperty("route." + i + ".template"));
            }
        }
        // Complete messages, not format strings: what a log handler reads is what is written
        for (int i = 0; routes.containsKey("route." + i + ".endpoint"); i++) {
            String method = routes.getProperty("route." + i + ".method");
            String template = routes.getProperty("route." + i + ".template");
            String policy = routes.getProperty("route." + i + ".policy");
            String route = routes.getProperty("route." + i + ".endpoint") + " (" + method + " " + template + ")";
            ExplicitValues explicit = values.get(policy);
            PermissionSpec spec = PermissionSpec.none();
            if (explicit != null) {
                Set<String> missing = new TreeSet<>(explicit.variables());
                missing.removeAll(variables(routes.getProperty("route." + i + ".variables")));
                if (!missing.isEmpty()) {
                    throw new IllegalStateException("The values of the policy " + policy + " use the path parameters "
                            + missing + ", which the route of " + route + " does not have");
                }
                spec = explicit.forCheck();
            }
            RoutePreview preview = enforcer.preview(method, template, spec);
            if (preview.getReason().isPresent()) {
                LOG.warn("Requests to " + route + " will be denied without asking the PDP: " + preview.getReason().get());
            } else if (preview.getKind() == RoutePreview.Kind.NOT_ENFORCED) {
                LOG.warn(letThrough(route, method));
            } else if (LOG.isDebugEnabled()) {
                LOG.debug("Checked " + route + ": " + preview);
            }
            // Quarkus REST serves HEAD with a GET method, unless a HEAD method has the same template
            if ("GET".equals(method) && !headRoutes.contains(template)
                    && enforcer.preview("HEAD", template, spec).getKind() == RoutePreview.Kind.NOT_ENFORCED) {
                LOG.warn(letThrough(route, "HEAD"));
            }
        }
        if (LOG.isDebugEnabled()) {
            for (int i = 0; routes.containsKey("unchecked." + i + ".endpoint"); i++) {
                LOG.debug(routes.getProperty("unchecked." + i + ".endpoint") + " is bound to the "
                        + routes.getProperty("unchecked." + i + ".policy") + " policy, but its route is only known at"
                        + " request time; it is not checked at startup");
            }
        }
    }

    private static String letThrough(String route, String method) {
        return "Requests to " + route + " with method " + method + " are let through without asking the PDP: the"
                + " action mapper exempts the method. Bind the endpoint to a policy authzen:<name> that sets the action"
                + " to enforce them";
    }

    // The values of each policy authzen:<name> that the application binds, by its full name
    private static Map<String, ExplicitValues> values(Properties routes, AuthZenEnforcerConfig config) {
        Map<String, String> bound = new LinkedHashMap<>();
        for (String kind : new String[] { "route", "unchecked" }) {
            for (int i = 0; routes.containsKey(kind + "." + i + ".endpoint"); i++) {
                bound.putIfAbsent(routes.getProperty(kind + "." + i + ".policy"),
                        routes.getProperty(kind + "." + i + ".endpoint"));
            }
        }
        Map<String, ExplicitValues> values = new LinkedHashMap<>();
        bound.forEach((policy, endpoint) -> {
            if (!policy.startsWith(AuthZenPolicyCreator.PREFIX)) {
                return;
            }
            String name = policy.substring(AuthZenPolicyCreator.PREFIX.length());
            AuthZenEnforcerConfig.PolicyConfig configured = config.policies().get(name);
            if (configured == null) {
                throw new IllegalStateException(AuthZenPolicyCreator.missingValues(name, endpoint));
            }
            values.put(policy, ExplicitValues.of(name, configured, config.resource().maxIdLength()));
        });
        Set<String> unused = config.policies().keySet().stream()
                .filter(name -> !bound.containsKey(AuthZenPolicyCreator.PREFIX + name))
                .collect(Collectors.toCollection(TreeSet::new));
        if (!unused.isEmpty()) {
            throw new IllegalStateException("quarkus.authzen-enforcer.policies has values for " + unused + ", but no"
                    + " resource class or method is bound to " + unused.stream()
                            .map(name -> AuthZenPolicyCreator.PREFIX + name).collect(Collectors.joining(", ")));
        }
        return values;
    }

    private static Set<String> variables(String names) {
        return names == null || names.isEmpty() ? Set.of() : new TreeSet<>(Arrays.asList(names.split(",")));
    }

    private static Properties load() {
        Properties routes = new Properties();
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing; the build of the application writes it");
            }
            routes.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
        return routes;
    }
}
