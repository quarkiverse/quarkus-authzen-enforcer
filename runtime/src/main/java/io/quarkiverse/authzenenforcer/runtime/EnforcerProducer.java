package io.quarkiverse.authzenenforcer.runtime;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.Enforcer;

/**
 * Produces the {@link AuthZenClient} and the {@link Enforcer} as reserve beans: an application replaces either by
 * declaring its own bean of that type. A reserve bean without a priority is not registered, so each has one.
 *
 * <p>
 * The PEP authenticates to the PDP with the application's {@link CredentialProvider} bean, when there is one.
 * Without such a bean, requests to the PDP carry no credential.
 */
@Singleton
public class EnforcerProducer {

    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    AuthZenClient authZenClient(AuthZenEnforcerConfig config, Instance<CredentialProvider> credentials) {
        AuthZenClient.Builder builder = AuthZenClient.builder().pdpUrl(config.pdpUrl());
        // Not isResolvable(): two providers must fail the application, not leave the PEP without a credential
        if (!credentials.isUnsatisfied()) {
            builder.credentials(credentials.get());
        }
        return builder.build();
    }

    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    Enforcer enforcer(AuthZenClient client) {
        return Enforcer.builder(client).build();
    }
}
