package io.quarkiverse.authzenenforcer.runtime;

import java.security.Permission;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import jakarta.inject.Singleton;
import jakarta.ws.rs.ServiceUnavailableException;

import org.jboss.logging.Logger;

import io.github.authzenenforcer.core.enforce.EnforcementResult;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.PermissionRequest;
import io.github.authzenenforcer.core.model.Resource;
import io.quarkus.runtime.Startup;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusPermission;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Context;
import io.vertx.core.Vertx;

/**
 * Answers the permission checks of Quarkus Security, such as those of {@code @PermissionsAllowed}, by asking the PDP,
 * when {@code quarkus.authzen-enforcer.permissions.enabled} is set.
 *
 * <p>
 * The name of a permission is the id of the resource, whose type is
 * {@code quarkus.authzen-enforcer.permissions.resource-type}, and its actions are the actions: every one of them must
 * be permitted, as one Access Evaluations request when there are several. Quarkus Security merges the actions of
 * permissions with the same name, so {@code @PermissionsAllowed({"doc:read", "doc:update"})} asks about both. A
 * permission without actions is denied without asking the PDP: AuthZEN has no request without an action. So is a
 * permission whose name, the resource id, is blank, contains control characters or is longer than
 * {@code quarkus.authzen-enforcer.resource.max-id-length}, as a path parameter of a route would be: a permission class
 * of the application may take its name from the request. A permission that a {@code @PermissionChecker} method of the
 * application decides is left to that method.
 *
 * <p>
 * The subject, the roles, the anonymous subject, fail-open and the error status work as for the {@code authzen}
 * policy. A check for which no decision could be obtained fails with {@link ServiceUnavailableException} when the
 * error status is {@code 503}, and is denied otherwise.
 */
@Singleton
@Startup
final class PermissionCheckAugmentor implements SecurityIdentityAugmentor {

    private static final Logger LOG = Logger.getLogger(PermissionCheckAugmentor.class);

    private final Enforcer enforcer;
    private final boolean enabled;
    private final String resourceType;
    private final boolean roles;
    private final boolean anonymous;
    private final int maxIdLength;

    PermissionCheckAugmentor(Enforcer enforcer, AuthZenEnforcerConfig config) {
        AuthZenEnforcerConfig.PermissionsConfig permissions = config.permissions();
        this.enforcer = enforcer;
        this.enabled = permissions.enabled();
        this.resourceType = enabled ? resourceType(permissions.resourceType()) : null;
        this.roles = config.subject().roles().property().isPresent();
        this.anonymous = config.anonymous().enabled();
        this.maxIdLength = config.resource().maxIdLength();
    }

    // At startup, so that a missing type stops the application rather than its first permission check
    private static String resourceType(Optional<String> configured) {
        String type = configured.orElseThrow(() -> new IllegalStateException(
                "quarkus.authzen-enforcer.permissions.enabled=true needs quarkus.authzen-enforcer.permissions.resource-type,"
                        + " the type of the resources that the permissions name"));
        if (type.isBlank() || !type.strip().equals(type) || type.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalStateException("quarkus.authzen-enforcer.permissions.resource-type must not be blank, start"
                    + " or end with whitespace, or contain control characters");
        }
        return type;
    }

    // Last, so that the roles that other augmentors add are seen
    @Override
    public int priority() {
        return Integer.MIN_VALUE;
    }

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        // Without an anonymous subject, the check of an anonymous caller is denied anyway
        if (!enabled || identity.isAnonymous() && !anonymous) {
            return Uni.createFrom().item(identity);
        }
        Optional<Map<String, Object>> claims = CallerClaims.of(identity)
                .map(c -> roles ? CallerRoles.attach(c, identity.getRoles()) : c);
        return Uni.createFrom().item(QuarkusSecurityIdentity.builder(identity)
                .addPermissionChecker(permission -> check(claims, permission))
                .build());
    }

    private Uni<Boolean> check(Optional<Map<String, Object>> claims, Permission permission) {
        // A @PermissionChecker method of the application decides it; null leaves it to the other checkers
        if (permission instanceof QuarkusPermission<?>) {
            return null;
        }
        PermissionRequest request;
        try {
            request = request(claims, permission);
        } catch (RuntimeException e) {
            // Not the name: it may come from the request
            LOG.warnf("A permission of type %s cannot be asked of the PDP: %s. Denied", permission.getClass().getName(),
                    e.getMessage());
            return Uni.createFrom().item(false);
        }
        if (request == null) {
            LOG.debugf("A permission without actions is not asked of the PDP. Denied");
            return Uni.createFrom().item(false);
        }
        Context context = Vertx.currentContext();
        return Uni.createFrom().completionStage(() -> enforcer.enforceAsync(request))
                .emitOn(command -> onContext(context, command))
                .onItemOrFailure().transformToUni((result, error) -> {
                    if (error != null) {
                        LOG.warnf("The authzen permission check failed with %s. Denied", error.getClass().getName());
                        return Uni.createFrom().item(false);
                    }
                    return toDecision(result);
                });
    }

    // Null for a permission without actions
    private PermissionRequest request(Optional<Map<String, Object>> claims, Permission permission) {
        String actions = permission.getActions();
        // Sorted, so that the same permission is the same request; the order of merged actions carries no meaning
        TreeSet<String> names = new TreeSet<>();
        if (actions != null) {
            for (String action : actions.split(",")) {
                if (!action.isBlank()) {
                    names.add(action.strip());
                }
            }
        }
        if (names.isEmpty()) {
            return null;
        }
        String id = permission.getName();
        if (id == null || id.isBlank() || id.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("its name is blank or contains control characters");
        }
        if (id.length() > maxIdLength) {
            throw new IllegalArgumentException("its name is longer than " + maxIdLength + " characters");
        }
        PermissionRequest.Builder request = PermissionRequest.builder()
                .resource(Resource.of(resourceType, id));
        names.forEach(request::action);
        claims.ifPresent(request::claims);
        return request.build();
    }

    // The PDP's answer arrives on a thread of the client, whose context class loader is not the application's: the
    // result is handed back to the request's Vert.x context
    private static void onContext(Context context, Runnable command) {
        if (context == null) {
            command.run();
        } else {
            context.runOnContext(ignored -> command.run());
        }
    }

    // Without a decision and with error status 503, the failure reaches Quarkus REST, which maps it to its status
    private static Uni<Boolean> toDecision(EnforcementResult result) {
        if (result.isAllowed()) {
            return Uni.createFrom().item(true);
        }
        if (result.getStatus().orElse(EnforcementResult.FORBIDDEN) == EnforcementResult.SERVICE_UNAVAILABLE) {
            return Uni.createFrom().failure(new ServiceUnavailableException());
        }
        return Uni.createFrom().item(false);
    }
}
