package io.quarkiverse.authzenenforcer.runtime;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.Enforcer;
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
 * The routes are those of {@link ProtectedRoutes}.
 */
@Singleton
final class ProtectedRoutesCheck {

    private static final Logger LOG = Logger.getLogger(ProtectedRoutesCheck.class);

    void check(@Observes StartupEvent event, Enforcer enforcer, AuthZenEnforcerConfig config) {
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
        if (LOG.isDebugEnabled()) {
            for (ProtectedRoutes.UncheckedMethod method : protectedRoutes.getUnchecked()) {
                LOG.debug(method.getEndpoint() + " is bound to the " + method.getPolicy() + " policy, but its route is"
                        + " only known at request time; it is not checked at startup");
            }
        }
    }
}
