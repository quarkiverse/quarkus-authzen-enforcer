package io.quarkiverse.authzenenforcer.runtime;

import java.util.Map;

import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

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

    /**
     * The subject of the evaluation requests, inferred from the caller's claims.
     *
     * @return the subject configuration
     */
    SubjectConfig subject();

    /**
     * Inference of the subject from the caller's claims: those of a JWT principal (Quarkus OIDC, SmallRye JWT), and
     * otherwise only {@code sub}, set to the name of the principal.
     */
    interface SubjectConfig {

        /**
         * Built-in set of subject properties.
         *
         * @return the profile
         */
        @WithDefault("default")
        SubjectProfile profile();

        /**
         * Claim that holds the subject id.
         *
         * @return the claim name
         */
        @WithDefault(SubjectResolver.Builder.DEFAULT_ID_CLAIM)
        String idClaim();

        /**
         * Type of the subject.
         *
         * @return the type
         */
        @WithDefault(SubjectResolver.Builder.DEFAULT_TYPE)
        String type();

        /**
         * Claims copied into subject properties, by property name, in addition to those of the profile; a property
         * of the profile is replaced. A claim nested in objects is named by a dotted path, such as
         * {@code realm_access.roles}. A claim that the caller does not have is left out.
         *
         * @return the claim paths by property name
         */
        @ConfigDocMapKey("property-name")
        Map<String, String> properties();
    }

    /**
     * Built-in sets of subject properties.
     */
    enum SubjectProfile {

        /**
         * No properties beyond those configured; the profile for Keycloak as the PDP.
         */
        DEFAULT,

        /**
         * The roles ({@code realm_access.roles}), client roles ({@code resource_access}) and groups of a Keycloak
         * access token, and type {@code client} for service accounts, recognized by the {@code client_id} claim that
         * Keycloak adds to client credentials tokens only. For Keycloak as the identity provider and another PDP:
         * Keycloak as the PDP denies such service accounts.
         */
        KEYCLOAK
    }
}
