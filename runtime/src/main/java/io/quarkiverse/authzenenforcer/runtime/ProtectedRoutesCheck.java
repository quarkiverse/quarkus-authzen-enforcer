package io.quarkiverse.authzenenforcer.runtime;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Singleton;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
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
 * The explicit values of a collection, such as {@code GET /documents}, get a warning when they take its id from the
 * path, so that callers choose the collection, or give it the type that a route of this check has for a single
 * resource, so that the PDP cannot tell the two apart. Values that set the action, the type and an id from the path
 * name a single resource on purpose, as for {@code GET /documents/{id}/download}.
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
        Optional<RouteOverrides> configured = EnforcerProducer.single(overrides, RouteOverrides.class);
        configured.ifPresent(values -> checkOverrides(values, protectedRoutes));
        checkCollections(protectedRoutes.getRoutes(), configured.orElse(RouteOverrides.none()));
        if (LOG.isDebugEnabled()) {
            for (ProtectedRoutes.UncheckedMethod method : protectedRoutes.getUnchecked()) {
                LOG.debug(method.getEndpoint() + " is bound to the " + method.getPolicy() + " policy, but its route is"
                        + " only known at request time; it is not checked at startup");
            }
        }
    }

    private static void checkCollections(List<ProtectedRoutes.Route> routes, RouteOverrides overrides) {
        Set<String> singleTypes = new HashSet<>();
        for (ProtectedRoutes.Route route : routes) {
            RoutePreview preview = route.getPreview();
            // A literal id can be the one of a collection whose route cannot be inferred
            if ((!preview.isCollection() || namesSingleResource(values(route, overrides)))
                    && preview.getResourceId().filter(ExplicitValues::isVariable).isPresent()) {
                preview.getResourceType().ifPresent(singleTypes::add);
            }
        }
        // The HEAD route of a GET method gives the same message
        Set<String> warnings = new LinkedHashSet<>();
        for (ProtectedRoutes.Route route : routes) {
            PermissionSpec values = values(route, overrides);
            if (!route.getPreview().isCollection() || namesSingleResource(values)) {
                continue;
            }
            Optional<String> sharedType = values.getResourceType().filter(singleTypes::contains);
            if (takesIdFromPath(values)) {
                warnings.add(route + " takes the id of its collection from the path; callers choose the collection that"
                        + " the PDP is asked about. Use a literal id");
            } else if (sharedType.isPresent()) {
                warnings.add(route + " asks about its collection with the type '" + sharedType.get() + "' of a single"
                        + " resource; the PDP cannot tell them apart. Use another type for the collection");
            }
        }
        warnings.forEach(LOG::warn);
    }

    // As the enforcer combines them
    private static PermissionSpec values(ProtectedRoutes.Route route, RouteOverrides overrides) {
        return route.getValues().orElse(overrides.forRoute(route.getMethod(), route.getTemplate()));
    }

    private static boolean namesSingleResource(PermissionSpec values) {
        return values.getAction().isPresent() && values.getResourceType().isPresent() && takesIdFromPath(values);
    }

    private static boolean takesIdFromPath(PermissionSpec values) {
        return values.getResourceId().filter(ExplicitValues::isVariable).isPresent();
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
