package io.quarkiverse.authzenenforcer.runtime;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import jakarta.enterprise.inject.Instance;
import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.quarkus.oidc.client.OidcClient;
import io.quarkus.oidc.client.OidcClients;

/**
 * Creates the {@link CredentialProvider} of an OIDC client. Registered only when the application has the Quarkus OIDC
 * client extension, so that no other class of the extension refers to it.
 */
@Singleton
class OidcClientCredentialsFactory {

    private final Instance<OidcClients> clients;

    OidcClientCredentialsFactory(Instance<OidcClients> clients) {
        this.clients = clients;
    }

    /**
     * Returns the provider of the named client, or of the default client.
     *
     * @param name the name of the client, empty for the default client
     * @param refreshTimeout how long callers wait for a token request
     * @return the provider
     * @throws IllegalStateException if the OIDC client is disabled or the name names no client
     */
    CredentialProvider credentials(Optional<String> name, Duration refreshTimeout) {
        // Disabled at build time with quarkus.oidc-client.enabled=false
        if (!clients.isResolvable()) {
            throw new IllegalStateException("quarkus.authzen-enforcer.oidc-client.enabled=true needs the Quarkus OIDC"
                    + " client, which quarkus.oidc-client.enabled=false disables");
        }
        // Not Optional.map: an unknown name must not fall back to the default client, which may serve another audience
        if (name.isPresent()) {
            OidcClient client = clients.get().getClient(name.get());
            if (client == null) {
                throw new IllegalStateException("quarkus.authzen-enforcer.oidc-client.name=" + name.get()
                        + " names no OIDC client; configure it with quarkus.oidc-client." + name.get() + ".*");
            }
            return credentials(client, "the OIDC client '" + name.get() + "'", refreshTimeout);
        }
        OidcClient client = clients.get().getClient();
        if (client == null) {
            throw new IllegalStateException("There is no default OIDC client; configure it with quarkus.oidc-client.*");
        }
        return credentials(client, "the default OIDC client", refreshTimeout);
    }

    private static CredentialProvider credentials(OidcClient client, String description, Duration refreshTimeout) {
        return new OidcClientCredentials(client, description, refreshTimeout, Clock.systemUTC());
    }
}
