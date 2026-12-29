package io.quarkiverse.authzenenforcer.runtime;

import java.util.List;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Singleton;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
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
 * An entry of the application's {@link RouteOverrides} bean that applies to none of these routes gets a warning, not a
 * failure: it may be for the method of a sub-resource, whose route only a request shows.
 * <p>
 * The routes are those of {@link ProtectedRoutes}.
 */
@Singleton
final class ProtectedRoutesCheck {

    private static final Logger LOG = Logger.getLogger(ProtectedRoutesCheck.class);

    void check(@Observes StartupEvent event, Enforcer enforcer, AuthZenEnforcerConfig config,
            Instance<RouteOverrides> overrides) {
        ProtectedRoutes protectedRoutes = ProtectedRoutes.of(enforcer, config);
        // Complete messages, not format strings: what a log handler reads is what is written
        for (ProtectedRoutes.Route route : protectedRoutes.getRoutes()) {
            RoutePreview preview = route.getPreview();
            boolean headOfGet = !route.getMethod().equals(route.getDeclaredMethod());
            if (preview.getReason().isPresent()) {
                if (!headOfGet) {
                    LOG.warn("Requests to " + route + " will be denied without asking the PDP: "
                            + preview.getReason().get());
                }
            } else if (preview.getKind() == RoutePreview.Kind.NOT_ENFORCED) {
                LOG.warn("Requests to " + route + " with method " + route.getMethod() + " are let through without"
                        + " asking the PDP: the action mapper exempts the method. Bind the endpoint to a policy"
                        + " authzen:<name> that sets the action to enforce them");
            } else if (!headOfGet && LOG.isDebugEnabled()) {
                LOG.debug("Checked " + route + ": " + preview);
            }
        }
        EnforcerProducer.single(overrides, RouteOverrides.class)
                .ifPresent(values -> checkOverrides(values, protectedRoutes));
        if (LOG.isDebugEnabled()) {
            for (ProtectedRoutes.UncheckedMethod method : protectedRoutes.getUnchecked()) {
                LOG.debug(method.getEndpoint() + " is bound to the " + method.getPolicy() + " policy, but its route is"
                        + " only known at request time; it is not checked at startup");
            }
        }
    }

    // The values of an entry that applies to no route are lost, and the route left to the inference
    private static void checkOverrides(RouteOverrides overrides, ProtectedRoutes protectedRoutes) {
        List<ProtectedRoutes.Route> routes = protectedRoutes.getRoutes();
        for (RouteOverrides.Entry entry : overrides.getEntries()) {
            String pattern = entry.getRoutePattern();
            if (routes.stream().anyMatch(route -> entry.appliesTo(route.getMethod(), route.getTemplate()))) {
                continue;
            }
            boolean otherMethod = routes.stream().anyMatch(route -> route.getTemplate().equals(pattern));
            LOG.warn("The RouteOverrides bean has values for " + entry.getMethod().map(method -> method + " ").orElse("")
                    + pattern + ", but " + (otherMethod
                            ? "the resource methods of that route that are bound to an authzen policy serve other methods"
                            : "no resource method bound to an authzen policy has that route")
                    + (protectedRoutes.getUnchecked().isEmpty() ? ""
                            : ". It has an effect only if it is the route of a sub-resource method, which is not checked"
                                    + " at startup"));
        }
    }
}
