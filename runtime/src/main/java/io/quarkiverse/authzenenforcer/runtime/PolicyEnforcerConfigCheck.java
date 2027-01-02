package io.quarkiverse.authzenenforcer.runtime;

import java.util.List;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.Config;
import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;

/**
 * Warns at startup about {@code quarkus.keycloak.policy-enforcer.*} configuration in an application without
 * {@code quarkus-keycloak-authorization}, as a migration from it can leave behind.
 * <p>
 * That extension denies every path by default, also one without an annotation; this one acts only where an annotation
 * asks it to. Quarkus reports such a property of a configuration file as unrecognized, but not that the paths it
 * protected can be open, and it does not report an environment variable. The warning names a property, never its value,
 * which can be a secret.
 * <p>
 * The bean exists only in an application without {@code quarkus-keycloak-authorization}, which would read the
 * properties.
 */
@Singleton
final class PolicyEnforcerConfigCheck {

    private static final Logger LOG = Logger.getLogger(PolicyEnforcerConfigCheck.class);

    void check(@Observes StartupEvent event, Config config) {
        List<String> keys = PolicyEnforcerKeys.in(config.getPropertyNames());
        if (!keys.isEmpty()) {
            // One name is enough to find the configuration: Quarkus lists each property of a file itself
            String configured = "'" + keys.get(0) + "'"
                    + (keys.size() == 1 ? " is" : " and " + (keys.size() - 1) + " more are");
            LOG.warn(configured + " configured but 'quarkus-keycloak-authorization' is not present; endpoints that only"
                    + " this configuration protected may be open. Protect them with annotations and remove it");
        }
    }
}
