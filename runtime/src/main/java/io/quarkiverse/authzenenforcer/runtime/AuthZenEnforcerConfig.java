package io.quarkiverse.authzenenforcer.runtime;

import java.util.Map;
import java.util.Optional;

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
     * HTTP status of a request for which no decision could be obtained: {@code 403}, which tells the client nothing
     * about the PDP, or {@code 503}, which tells it to try again later. Any other value stops the application at
     * startup.
     *
     * @return the status
     */
    @WithDefault("403")
    int errorStatus();

    /**
     * Whether to let requests through when the PDP is unavailable: it cannot be reached, does not answer in time,
     * answers with a {@code 5xx} status or keeps answering {@code 429}, or its circuit breaker is open.
     *
     * It applies to the whole application and only to an unavailable PDP. A deny, a refused inference, an anonymous
     * caller and failures that are not transient, such as a rejected PEP credential ({@code 401}/{@code 403}) or an
     * invalid PDP response, still deny. A warning is logged at startup and, at most once a minute, whenever a request
     * is let through without a decision.
     *
     * @return whether requests are let through without a decision
     */
    @WithDefault("false")
    boolean failOpen();

    /**
     * The subject of the evaluation requests, inferred from the caller's claims.
     *
     * @return the subject configuration
     */
    SubjectConfig subject();

    /**
     * Callers that are not authenticated.
     *
     * @return the anonymous caller configuration
     */
    AnonymousConfig anonymous();

    /**
     * Callers that are not authenticated: by default they are denied without asking the PDP.
     */
    interface AnonymousConfig {

        /**
         * Whether to ask the PDP about anonymous callers, with the subject below. Otherwise they are denied without
         * asking it.
         *
         * @return whether the PDP decides for anonymous callers
         */
        @WithDefault("false")
        boolean enabled();

        /**
         * Type of the subject of anonymous callers.
         *
         * @return the type
         */
        @WithDefault("anonymous")
        String type();

        /**
         * Id of the subject of anonymous callers.
         *
         * @return the id
         */
        @WithDefault("anonymous")
        String id();
    }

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

        /**
         * The roles of the caller's security identity, written into a subject property.
         *
         * @return the roles configuration
         */
        RolesConfig roles();
    }

    /**
     * The roles of the caller's {@code SecurityIdentity} in a subject property, for PDPs that evaluate the roles a
     * request carries instead of looking them up.
     */
    interface RolesConfig {

        /**
         * Subject property that holds the roles, such as {@code roles}, as a JSON array of strings. Its name is used as
         * it is: a name with a dot, such as {@code cerbos.roles}, is one property. The property is left out when the
         * caller has no roles, and replaces a property of the same name from the profile. Unset, the roles are not
         * sent.
         *
         * @return the property name
         */
        Optional<String> property();

        /**
         * Prefix of the roles that count, which is removed, such as {@code app-}. Unset, every role counts as it is.
         *
         * @return the prefix
         */
        Optional<String> prefix();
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
