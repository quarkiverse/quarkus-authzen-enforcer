package io.quarkiverse.authzenenforcer.test;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.client.CircuitBreakerOptions;

/**
 * Replaces the client of the extension with one that asks the PDP once, without retries, and has no circuit breaker:
 * each request of a test then sees the PDP's answer to it, not a breaker opened by an earlier test.
 */
@Singleton
public class SingleAttemptClient {

    @Produces
    @Singleton
    AuthZenClient client(@ConfigProperty(name = "quarkus.authzen-enforcer.pdp.url") String pdpUrl) {
        return AuthZenClient.builder().pdpUrl(pdpUrl)
                .maxRetries(0)
                .circuitBreaker(CircuitBreakerOptions.disabled())
                .build();
    }
}
