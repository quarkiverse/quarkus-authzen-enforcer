package io.quarkiverse.authzenenforcer.runtime;

import java.util.Optional;

import jakarta.inject.Singleton;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.client.ClientStatus;
import io.github.authzenenforcer.core.event.BreakerTransition;
import io.github.authzenenforcer.core.event.MetadataRefresh;

/**
 * The readiness check {@code authzen}, registered when {@code quarkus.authzen-enforcer.health.enabled} is set and the
 * application has SmallRye Health. It reads the state of the client and never calls the PDP: it is down while the
 * circuit breaker of the Authorization API is open or after a failed metadata refresh, and up otherwise, also before
 * the first request and for a client that reports no state.
 * <p>
 * The response carries the status only. Quarkus serves the health endpoints without authentication by default, and
 * the state of the breakers and the failures of the client are for the metrics, not for any caller.
 */
@Readiness
@Singleton
public class AuthZenReadinessCheck implements HealthCheck {

    private static final String NAME = "authzen";

    private final AuthZenClient client;

    AuthZenReadinessCheck(AuthZenClient client) {
        this.client = client;
    }

    @Override
    public HealthCheckResponse call() {
        return HealthCheckResponse.named(NAME).status(ready()).build();
    }

    private boolean ready() {
        Optional<ClientStatus> current;
        try {
            current = client.status();
        } catch (RuntimeException e) {
            // Calls fail as well then
            return false;
        }
        return current.map(status -> status.getAuthorizationApiBreaker() != BreakerTransition.State.OPEN
                && status.getLastMetadataRefresh().map(MetadataRefresh::getResult)
                        .orElse(null) != MetadataRefresh.Result.FAILED)
                .orElse(true);
    }
}
