package io.quarkiverse.authzenenforcer.runtime;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;

/**
 * Configuration of the AuthZEN enforcer.
 */
@ConfigMapping(prefix = "quarkus.authzen-enforcer")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface AuthZenEnforcerConfig {

    /**
     * Base URL of the Policy Decision Point (PDP), for example {@code https://pdp.example.com}.
     *
     * The endpoints are discovered from the PDP metadata at {@code /.well-known/authzen-configuration}
     * below this URL; when the PDP publishes no metadata ({@code 404}), the default paths of the AuthZEN
     * Authorization API are used. Every other failure to read the metadata denies.
     */
    String pdpUrl();
}
