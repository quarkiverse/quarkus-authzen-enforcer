package io.quarkiverse.authzenenforcer.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RoutePreview;

/**
 * The resource methods bound to the {@value AuthZenHttpSecurityPolicy#NAME} policies, as the build of the application
 * wrote them, each with what the enforcer of the running application infers for its requests.
 * <p>
 * Not an API of the extension: the startup check of the routes and the Dev UI read it, and it may change in any
 * release.
 * <p>
 * The build writes the routes to {@value #RESOURCE}: for route {@code i} from 0, {@code route.i.endpoint} (the
 * resource method, as {@code Class#method}), {@code route.i.method} (the HTTP method), {@code route.i.template} (the
 * template that Quarkus REST reports at request time), {@code route.i.variables} (the names of its path parameters,
 * comma-separated) and {@code route.i.policy} (the name of the policy); for unchecked method {@code i},
 * {@code unchecked.i.endpoint} and {@code unchecked.i.policy}, a bound method whose template only a request shows,
 * such as a method of a sub-resource.
 */
public final class ProtectedRoutes {

    /** The resource that the build writes the routes to. */
    static final String RESOURCE = "META-INF/quarkus-authzen-enforcer-routes.properties";

    private final List<Route> routes;
    private final List<UncheckedMethod> unchecked;

    private ProtectedRoutes(List<Route> routes, List<UncheckedMethod> unchecked) {
        this.routes = List.copyOf(routes);
        this.unchecked = List.copyOf(unchecked);
    }

    /**
     * Reads the routes that the build wrote and previews each with the enforcer and the configuration of the
     * application. A {@code GET} method without a {@code HEAD} method of the same template gets a second route with
     * the method {@code HEAD}, since Quarkus REST serves {@code HEAD} with it.
     *
     * @param enforcer the enforcer of the application
     * @param config the configuration of the extension
     * @return the routes, in the order of the build
     * @throws IllegalStateException if a policy {@code authzen:<name>} has no values, if values belong to no policy
     *         that the application binds, or if values use a path parameter that a route bound to their policy does not
     *         have
     */
    public static ProtectedRoutes of(Enforcer enforcer, AuthZenEnforcerConfig config) {
        Objects.requireNonNull(enforcer, "enforcer must not be null");
        Objects.requireNonNull(config, "config must not be null");
        Properties written = load();
        Map<String, ExplicitValues> values = values(written, config);
        Set<String> headTemplates = new HashSet<>();
        for (int i = 0; written.containsKey("route." + i + ".endpoint"); i++) {
            if ("HEAD".equals(written.getProperty("route." + i + ".method"))) {
                headTemplates.add(written.getProperty("route." + i + ".template"));
            }
        }
        List<Route> routes = new ArrayList<>();
        for (int i = 0; written.containsKey("route." + i + ".endpoint"); i++) {
            String endpoint = written.getProperty("route." + i + ".endpoint");
            String method = written.getProperty("route." + i + ".method");
            String template = written.getProperty("route." + i + ".template");
            String policy = written.getProperty("route." + i + ".policy");
            ExplicitValues explicit = values.get(policy);
            PermissionSpec spec = PermissionSpec.none();
            if (explicit != null) {
                Set<String> missing = new TreeSet<>(explicit.variables());
                missing.removeAll(variables(written.getProperty("route." + i + ".variables")));
                if (!missing.isEmpty()) {
                    throw new IllegalStateException("The values of the policy " + policy + " use the path parameters "
                            + missing + ", which the route of " + endpoint + " (" + method + " " + template + ")"
                            + " does not have");
                }
                spec = explicit.forCheck();
            }
            routes.add(new Route(endpoint, method, method, template, policy, spec,
                    enforcer.preview(method, template, spec)));
            if ("GET".equals(method) && !headTemplates.contains(template)) {
                routes.add(new Route(endpoint, method, "HEAD", template, policy, spec,
                        enforcer.preview("HEAD", template, spec)));
            }
        }
        List<UncheckedMethod> unchecked = new ArrayList<>();
        for (int i = 0; written.containsKey("unchecked." + i + ".endpoint"); i++) {
            unchecked.add(new UncheckedMethod(written.getProperty("unchecked." + i + ".endpoint"),
                    written.getProperty("unchecked." + i + ".policy")));
        }
        return new ProtectedRoutes(routes, unchecked);
    }

    /**
     * Returns the routes and what their requests are inferred to.
     *
     * @return the routes, in the order of the build, each {@code HEAD} route of a {@code GET} method after it
     */
    public List<Route> getRoutes() {
        return routes;
    }

    /**
     * Returns the bound methods whose route only a request shows, such as the methods of a sub-resource.
     *
     * @return the methods, in the order of the build
     */
    public List<UncheckedMethod> getUnchecked() {
        return unchecked;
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

    /** A route of a bound resource method, with what its requests are inferred to. */
    public static final class Route {

        private final String endpoint;
        private final String declaredMethod;
        private final String method;
        private final String template;
        private final String policy;
        private final PermissionSpec values;
        private final RoutePreview preview;

        private Route(String endpoint, String declaredMethod, String method, String template, String policy,
                PermissionSpec values, RoutePreview preview) {
            this.endpoint = endpoint;
            this.declaredMethod = declaredMethod;
            this.method = method;
            this.template = template;
            this.policy = policy;
            this.values = values;
            this.preview = preview;
        }

        /**
         * Returns the resource method.
         *
         * @return the method, as {@code Class#method}
         */
        public String getEndpoint() {
            return endpoint;
        }

        /**
         * Returns the HTTP method of the resource method.
         *
         * @return the method, such as {@code GET}
         */
        public String getDeclaredMethod() {
            return declaredMethod;
        }

        /**
         * Returns the HTTP method of the requests: the declared one, or {@code HEAD} for the {@code HEAD} route of a
         * {@code GET} method.
         *
         * @return the method
         */
        public String getMethod() {
            return method;
        }

        /**
         * Returns the template that Quarkus REST reports for the requests, with the HTTP root path.
         *
         * @return the template, such as {@code /documents/{id}}
         */
        public String getTemplate() {
            return template;
        }

        /**
         * Returns the name of the policy that the resource method is bound to.
         *
         * @return the name, such as {@code authzen} or {@code authzen:archive}
         */
        public String getPolicy() {
            return policy;
        }

        // The values of a policy authzen:<name>, with path parameters as they are written; not those of the
        // RouteOverrides bean
        PermissionSpec getValues() {
            return values;
        }

        /**
         * Returns what the requests are inferred to, with the configuration of the application.
         *
         * @return the preview
         */
        public RoutePreview getPreview() {
            return preview;
        }

        /**
         * Returns the resource method and the route, for messages.
         *
         * @return such as {@code org.acme.Documents#read (GET /documents/{id})}
         */
        @Override
        public String toString() {
            return endpoint + " (" + declaredMethod + " " + template + ")";
        }
    }

    /** A bound resource method whose route only a request shows. */
    public static final class UncheckedMethod {

        private final String endpoint;
        private final String policy;

        private UncheckedMethod(String endpoint, String policy) {
            this.endpoint = endpoint;
            this.policy = policy;
        }

        /**
         * Returns the resource method.
         *
         * @return the method, as {@code Class#method}
         */
        public String getEndpoint() {
            return endpoint;
        }

        /**
         * Returns the name of the policy that the resource method is bound to.
         *
         * @return the name
         */
        public String getPolicy() {
            return policy;
        }
    }
}
