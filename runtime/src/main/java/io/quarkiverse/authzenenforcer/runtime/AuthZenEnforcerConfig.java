package io.quarkiverse.authzenenforcer.runtime;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.ResourceInferrer;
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
     * The Policy Decision Point (PDP) and the client that calls it.
     *
     * @return the PDP configuration
     */
    PdpConfig pdp();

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
     * The resource of the evaluation requests, inferred from the matched route template.
     *
     * @return the resource configuration
     */
    ResourceConfig resource();

    /**
     * The credential of the PEP from a Quarkus OIDC client.
     *
     * @return the OIDC client configuration
     */
    OidcClientConfig oidcClient();

    /**
     * Explicit values of the policies {@code authzen:<policy-name>}, which a resource class or method is bound to with
     * {@code @AuthorizationPolicy(name = "authzen:<policy-name>")}. Each value replaces only its own part of what the
     * policy infers from the route. A value that is exactly a path parameter in braces, such as {@code {id}}, is the
     * value of that parameter in the request.
     *
     * @return the explicit values by policy name
     */
    @ConfigDocMapKey("policy-name")
    Map<String, PolicyConfig> policies();

    interface PolicyConfig {

        /**
         * Action, such as {@code cancel}, instead of the one of the HTTP method.
         *
         * @return the action
         */
        Optional<String> action();

        /**
         * Resource type, instead of the static segment of the route.
         *
         * @return the resource type
         */
        Optional<String> resourceType();

        /**
         * Resource id, such as {@code {id}}, instead of the path parameter of the route.
         *
         * @return the resource id
         */
        Optional<String> resourceId();

        /**
         * Resource properties, by name. Each replaces only the inferred property of the same name, such as
         * {@code parent}.
         *
         * @return the resource properties
         */
        @ConfigDocMapKey("property-name")
        Map<String, String> resourceProperties();

        /**
         * Members of the request context, by name.
         *
         * @return the context members
         */
        @ConfigDocMapKey("member-name")
        Map<String, String> context();
    }

    /**
     * Permission checks of Quarkus Security, such as those of {@code @PermissionsAllowed}, answered by the PDP.
     *
     * @return the permissions configuration
     */
    PermissionsConfig permissions();

    /**
     * What the meters and the spans of {@code metrics.enabled} and {@code tracing.enabled} say about each evaluation.
     *
     * @return the observability configuration
     */
    ObservabilityConfig observability();

    interface PermissionsConfig {

        /**
         * Whether the PDP answers the permission checks of Quarkus Security, such as {@code @PermissionsAllowed("doc:read")}.
         * The name of a permission is the id of the resource, of the type below, and every one of its actions must be
         * permitted. A permission without actions is denied. A permission that a {@code @PermissionChecker} method of
         * the application decides is left to that method.
         *
         * @return whether the PDP answers permission checks
         */
        @WithDefault("false")
        boolean enabled();

        /**
         * Type of the resource of a permission check, such as {@code document}. Required when permission checks are
         * enabled.
         *
         * @return the type
         */
        Optional<String> resourceType();
    }

    /**
     * The credential the PEP presents to the PDP, from a client of the Quarkus OIDC client extension
     * ({@code quarkus-oidc-client}), typically with the client credentials grant. The PEP authenticates with its own
     * identity: the token goes to the PDP with every request, so the client must not serve another audience.
     *
     * The token is a bearer token. It is cached until shortly before it expires, by the client's
     * {@code refresh-token-time-skew} when it is set, otherwise by 60 seconds but by at most half its lifetime, and
     * requested again when the PDP rejects it. A token request that takes longer than {@code pdp.request-timeout} is cancelled.
     * An application that also
     * declares a {@code CredentialProvider} bean, or that enables this without the OIDC client extension, stops at
     * startup.
     */
    interface OidcClientConfig {

        /**
         * Whether the PEP authenticates to the PDP with a token of an OIDC client.
         *
         * @return whether the OIDC client supplies the credential
         */
        @WithDefault("false")
        boolean enabled();

        /**
         * Name of the OIDC client, as in {@code quarkus.oidc-client.<name>.*}. Without it, the default client is used.
         *
         * @return the name of the client
         */
        Optional<String> name();
    }

    /**
     * The Policy Decision Point (PDP) and the client that calls it. An invalid value stops the application at startup.
     */
    interface PdpConfig {

        /**
         * Base URL of the PDP, for example {@code https://pdp.example.com}.
         *
         * @return the base URL
         */
        String url();

        /**
         * Timeout for establishing a connection to the PDP. Must be positive.
         *
         * @return the connect timeout
         */
        @WithDefault("5s")
        Duration connectTimeout();

        /**
         * Timeout for one request to the PDP, from asking the credential provider for the credential until the
         * complete response is received. No retry starts once it has passed since the first attempt. Must be positive.
         *
         * @return the request timeout
         */
        @WithDefault("5s")
        Duration requestTimeout();

        /**
         * How often a request is repeated after a failure that is likely to be transient: a connection failure, or
         * HTTP {@code 429}, {@code 502}, {@code 503} or {@code 504}. From {@code 0}, which disables retries, to
         * {@code 10}. AuthZEN requests have no side effects, so repeating them is safe.
         *
         * @return the maximum number of retries
         */
        @WithDefault("" + AuthZenClient.Builder.DEFAULT_MAX_RETRIES)
        int maxRetries();

        /**
         * Whether the endpoints are discovered from the PDP metadata at {@code /.well-known/authzen-configuration}
         * below the URL. When the PDP publishes no metadata ({@code 404}), the default paths of the AuthZEN
         * Authorization API are used; every other failure to read the metadata denies. When disabled, the default
         * paths are used without asking.
         *
         * @return whether to discover the endpoints
         */
        @WithDefault("true")
        boolean discovery();
    }

    /**
     * Inference of the resource from the matched route template: its type from the static segment before the id
     * variable, its id from that variable.
     */
    interface ResourceConfig {

        /**
         * Whether to turn plural route segments into singular resource types, such as {@code documents} into
         * {@code document}. The rules are conservative: {@code ies} becomes {@code y}; {@code sses}, {@code xes},
         * {@code zzes}, {@code ches} and {@code shes} lose {@code es}; any other final {@code s} is dropped, except in
         * words ending in {@code ss}, {@code us} and {@code is}. Name irregular words in {@code type-names}.
         *
         * @return whether segments are singularized
         */
        @WithDefault("false")
        boolean singularize();

        /**
         * Longest resource id accepted from a path parameter, in characters. A request with a longer id is denied
         * without asking the PDP.
         *
         * @return the limit, a positive number
         */
        @WithDefault("" + ResourceInferrer.Builder.DEFAULT_MAX_ID_LENGTH)
        int maxIdLength();

        /**
         * Resource type of a route segment, such as {@code analysis} for {@code analyses}, whether or not segments are
         * singularized.
         *
         * @return the resource types by route segment
         */
        @ConfigDocMapKey("segment")
        Map<String, String> typeNames();

        /**
         * Resource type of a collection route, such as {@code GET /documents}, whose id is the type of its resources:
         * {@code {"type": "collection", "id": "documents"}}. Use a type that no single resource has.
         *
         * @return the type
         */
        @WithDefault(ResourceInferrer.Builder.DEFAULT_COLLECTION_TYPE)
        String collectionType();

        /**
         * How long a request waits for the {@code ResourcePropertyLoader} bean of the application, if there is one.
         * When the time is up, the request is denied with the status of {@code error-status}; {@code fail-open} does
         * not let it through.
         *
         * @return the timeout, a positive duration
         */
        @WithDefault("5s")
        Duration propertyTimeout();
    }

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

    /** Details of the meters and the spans. */
    interface ObservabilityConfig {

        /**
         * Whether the meters carry the resource type of a single evaluation as a tag, and the spans as an attribute.
         * Every resource type adds time series: enable it only if the types are few and fixed.
         *
         * @return whether the resource type is recorded
         */
        @WithDefault("false")
        boolean resourceType();

        /**
         * Whether the meters carry the action name of a single evaluation as a tag, and the spans as an attribute.
         * Every action name adds time series: enable it only if the names are few and fixed.
         *
         * @return whether the action name is recorded
         */
        @WithDefault("false")
        boolean actionName();
    }
}
