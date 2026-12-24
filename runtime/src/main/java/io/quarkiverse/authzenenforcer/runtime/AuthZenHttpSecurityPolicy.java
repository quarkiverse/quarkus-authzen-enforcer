package io.quarkiverse.authzenenforcer.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.enterprise.context.ContextNotActiveException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.core.UriInfo;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.EnforcementResult;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RequestDescription;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.HttpSecurityPolicy;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import io.vertx.ext.web.RoutingContext;

/**
 * The HTTP security policy named {@value #NAME}: asks the PDP whether the caller may run the matched Jakarta REST
 * resource method, with the request inferred from the matched route template and its path parameters.
 *
 * <p>
 * The build adds one more instance for each name {@code authzen:<name>} that the application binds, with the explicit
 * values of {@code quarkus.authzen-enforcer.policies.<name>.*}; each value replaces only its own part of the inferred
 * request.
 *
 * <p>
 * Bind it with {@code @AuthorizationPolicy(name = "authzen")} on a resource class or method. It then runs after
 * Quarkus REST has matched the resource method, so the resource type and id come from the route template, never
 * from the raw request URI. Bound at the Vert.x level (path configuration without {@code applies-to=JAXRS}), no
 * resource method is matched yet, and the policy denies.
 *
 * <p>
 * An anonymous caller is denied without asking the PDP, unless {@code quarkus.authzen-enforcer.anonymous.enabled} is
 * set. A request for which no decision could be obtained is answered with
 * {@code quarkus.authzen-enforcer.error-status}, {@code 403} by default, unless {@code quarkus.authzen-enforcer.fail-open}
 * lets it through because the PDP is unavailable. A failure of the policy itself denies.
 */
@Singleton
public final class AuthZenHttpSecurityPolicy implements HttpSecurityPolicy {

    /** The policy name for {@code @AuthorizationPolicy}. */
    public static final String NAME = "authzen";

    private static final Logger LOG = Logger.getLogger(AuthZenHttpSecurityPolicy.class);

    private final Enforcer enforcer;
    private final UriInfo uriInfo;
    private final boolean roles;
    private final String name;
    // Null for the policy without explicit values
    private final ExplicitValues values;

    @Inject
    AuthZenHttpSecurityPolicy(Enforcer enforcer, UriInfo uriInfo, AuthZenEnforcerConfig config) {
        this(NAME, null, enforcer, uriInfo, config);
    }

    AuthZenHttpSecurityPolicy(String name, ExplicitValues values, Enforcer enforcer, UriInfo uriInfo,
            AuthZenEnforcerConfig config) {
        this.name = name;
        this.values = values;
        this.enforcer = enforcer;
        this.uriInfo = uriInfo;
        this.roles = config.subject().roles().property().isPresent();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Uni<CheckResult> checkPermission(RoutingContext event, Uni<SecurityIdentity> identity,
            AuthorizationRequestContext requestContext) {
        String pattern;
        Map<String, String> variables = new LinkedHashMap<>();
        try {
            // Jakarta REST 4.0: the template of the matched resource method, class path included
            pattern = uriInfo.getMatchedResourceTemplate();
            if (pattern != null) {
                uriInfo.getPathParameters(true).forEach((name, values) -> variables.put(name, values.get(0)));
            }
        } catch (ContextNotActiveException e) {
            LOG.warn("The authzen policy ran before Quarkus REST matched a resource method; bind it with"
                    + " @AuthorizationPolicy, or with applies-to=JAXRS in path configuration. Denied");
            return CheckResult.deny();
        }
        if (pattern == null) {
            LOG.warn("The authzen policy ran without a matched resource method. Denied");
            return CheckResult.deny();
        }
        PermissionSpec spec;
        try {
            spec = values == null ? PermissionSpec.none() : values.resolve(variables);
        } catch (IllegalStateException e) {
            LOG.warn("The " + name + " policy cannot be applied to " + pattern + ": " + e.getMessage() + ". Denied");
            return CheckResult.deny();
        } catch (IllegalArgumentException e) {
            // The caller's input: logged at debug level, as the inference logs it
            LOG.debug("Denied without asking the PDP: " + e.getMessage() + " in route " + pattern);
            return CheckResult.deny();
        }
        String method = event.request().method().name();
        Context context = Vertx.currentContext();
        return identity.onItem().transformToUni(caller -> {
            RequestDescription.Builder request = RequestDescription.builder()
                    .method(method)
                    .routePattern(pattern)
                    .pathVariables(variables);
            // Without claims the caller is anonymous: the inference denies without asking the PDP, unless an
            // anonymous subject is configured
            CallerClaims.of(caller)
                    .map(claims -> roles ? CallerRoles.attach(claims, caller.getRoles()) : claims)
                    .ifPresent(request::claims);
            return Uni.createFrom().completionStage(() -> enforcer.enforceAsync(request.build(), spec));
        }).emitOn(command -> onContext(context, command)).onItemOrFailure().transform((result, error) -> {
            if (error != null) {
                LOG.warnf("The authzen policy failed with %s. Denied", error.getClass().getName());
                return CheckResult.DENY;
            }
            return toCheckResult(result);
        });
    }

    // The PDP's answer arrives on a thread of the client, whose context class loader is not the application's: the
    // result is handed back to the request's Vert.x context before it is mapped
    private static void onContext(Context context, Runnable command) {
        if (context == null) {
            command.run();
        } else {
            context.runOnContext(ignored -> command.run());
        }
    }

    // A deny becomes 403, or for an anonymous caller an authentication challenge, in Quarkus Security. A request
    // without a decision answered with 503 bypasses it: Quarkus REST maps the exception to its status.
    private static CheckResult toCheckResult(EnforcementResult result) {
        if (result.isAllowed()) {
            return CheckResult.PERMIT;
        }
        if (result.getStatus().orElse(EnforcementResult.FORBIDDEN) == EnforcementResult.SERVICE_UNAVAILABLE) {
            throw new ServiceUnavailableException();
        }
        return CheckResult.DENY;
    }
}
