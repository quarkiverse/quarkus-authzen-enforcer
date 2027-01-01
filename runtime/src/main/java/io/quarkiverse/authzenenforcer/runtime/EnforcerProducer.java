package io.quarkiverse.authzenenforcer.runtime;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.AmbiguousResolutionException;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.auth.CredentialProvider;
import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.ActionMapper;
import io.github.authzenenforcer.core.enforce.EnforcementPolicy;
import io.github.authzenenforcer.core.enforce.EnforcementResult;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.core.enforce.RequestInferrer;
import io.github.authzenenforcer.core.enforce.ResourceInferrer;
import io.github.authzenenforcer.core.enforce.ResourcePropertyLoader;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.github.authzenenforcer.core.model.Subject;
import io.github.authzenenforcer.core.spi.PepListener;
import io.github.authzenenforcer.core.spi.PepTracer;
import io.quarkus.arc.All;
import io.quarkus.runtime.Startup;

/**
 * Produces the {@link AuthZenClient}, the {@link Enforcer}, the {@link ResourceInferrer} and the
 * {@link SubjectResolver} as reserve beans: an application replaces any of them by declaring its own bean of that type.
 * The roles and the anonymous subject of the configuration apply to the reserve {@link Enforcer}, whichever
 * {@link SubjectResolver} it uses. A reserve bean without a priority is not registered, so each has one.
 *
 * <p>
 * The PEP authenticates to the PDP with the application's {@link CredentialProvider} bean, when there is one, or with
 * a token of a Quarkus OIDC client, when {@code quarkus.authzen-enforcer.oidc-client.enabled} is set. Without either,
 * requests to the PDP carry no credential.
 *
 * <p>
 * The reserve beans combine the configuration with the application's beans of authzen-enforcer's other SPIs: an
 * {@link ActionMapper}, a {@link RouteOverrides} and a {@link ResourcePropertyLoader} for the {@link Enforcer}, one at
 * most of each, and every {@link PepListener}, for both the {@link AuthZenClient} and the {@link Enforcer}, in the order
 * of their priority, and a {@link PepTracer}, one at most, for the {@link AuthZenClient}.
 */
@Singleton
public class EnforcerProducer {

    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    AuthZenClient authZenClient(AuthZenEnforcerConfig config, Instance<CredentialProvider> credentials,
            Instance<OidcClientCredentialsFactory> oidcClients, @All List<PepListener> listeners,
            Instance<PepTracer> tracers) {
        AuthZenEnforcerConfig.PdpConfig pdp = config.pdp();
        AuthZenClient.Builder builder = AuthZenClient.builder().pdpUrl(pdp.url()).discovery(pdp.discovery());
        // The client checks the values; the message names the setting
        set("pdp.connect-timeout", pdp.connectTimeout(), builder::connectTimeout);
        set("pdp.request-timeout", pdp.requestTimeout(), builder::requestTimeout);
        set("pdp.max-retries", pdp.maxRetries(), builder::maxRetries);
        AuthZenEnforcerConfig.OidcClientConfig oidcClient = config.oidcClient();
        if (oidcClient.enabled()) {
            // Two sources of the PEP's credential must fail the application, not leave it to chance which one is used
            if (!credentials.isUnsatisfied()) {
                throw new IllegalStateException("quarkus.authzen-enforcer.oidc-client.enabled=true and a "
                        + "CredentialProvider bean both supply the PEP's credential; keep one of them");
            }
            if (oidcClients.isUnsatisfied()) {
                throw new IllegalStateException("quarkus.authzen-enforcer.oidc-client.enabled=true needs the Quarkus"
                        + " OIDC client extension, quarkus-oidc-client");
            }
            builder.credentials(oidcClients.get().credentials(oidcClient.name(), pdp.requestTimeout()));
        } else if (!credentials.isUnsatisfied()) {
            // Not isResolvable(): two providers must fail the application, not leave the PEP without a credential
            builder.credentials(credentials.get());
        }
        // @All sorts by priority, the highest first
        listeners.forEach(builder::listener);
        single(tracers, PepTracer.class).ifPresent(builder::tracer);
        return builder.build();
    }

    private static <T> void set(String name, T value, Consumer<T> setter) {
        try {
            setter.accept(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "quarkus.authzen-enforcer." + name + "=" + value + " is invalid: " + e.getMessage(), e);
        }
    }

    // At startup, so that inconsistent role, anonymous or error status settings stop the application rather than its
    // first request
    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    @Startup
    Enforcer enforcer(AuthZenClient client, SubjectResolver subjects, ResourceInferrer resources,
            Instance<ActionMapper> actions, Instance<RouteOverrides> overrides, Instance<ResourcePropertyLoader> loaders,
            @All List<PepListener> listeners, AuthZenEnforcerConfig config) {
        // Without Quarkus Security, nothing checks permissions: the opt-in must fail the application, not do nothing
        if (config.permissions().enabled() && !present("io.quarkus.security.runtime.QuarkusSecurityIdentity")) {
            throw new IllegalStateException("quarkus.authzen-enforcer.permissions.enabled=true needs the Quarkus"
                    + " Security extension, quarkus-security");
        }
        SubjectResolver resolver = CallerRoles.mapping(config.subject())
                .map(mapping -> CallerRoles.resolver(subjects, mapping))
                .orElse(subjects);
        RequestInferrer.Builder inferrer = RequestInferrer.builder().resourceInferrer(resources).subjectResolver(resolver);
        single(actions, ActionMapper.class).ifPresent(inferrer::actionMapper);
        single(overrides, RouteOverrides.class).ifPresent(inferrer::overrides);
        AuthZenEnforcerConfig.AnonymousConfig anonymous = config.anonymous();
        if (anonymous.enabled()) {
            inferrer.anonymousSubject(Subject.of(anonymous.type(), anonymous.id()));
        }
        Enforcer.Builder enforcer = Enforcer.builder(client).inferrer(inferrer.build()).policy(policy(config));
        set("resource.property-timeout", config.resource().propertyTimeout(), enforcer::resourcePropertyTimeout);
        single(loaders, ResourcePropertyLoader.class).ifPresent(enforcer::resourcePropertyLoader);
        listeners.forEach(enforcer::listener);
        return enforcer.build();
    }

    // Not isResolvable(): two beans must fail the application, not leave it to chance which one is used
    static <T> Optional<T> single(Instance<T> beans, Class<T> type) {
        if (beans.isUnsatisfied()) {
            return Optional.empty();
        }
        try {
            return Optional.of(beans.get());
        } catch (AmbiguousResolutionException e) {
            throw new IllegalStateException("The application declares more than one " + type.getSimpleName()
                    + " bean; keep one of them. " + e.getMessage(), e);
        }
    }

    private static boolean present(String className) {
        try {
            Class.forName(className, false, EnforcerProducer.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static EnforcementPolicy policy(AuthZenEnforcerConfig config) {
        int status = config.errorStatus();
        if (status != EnforcementResult.FORBIDDEN && status != EnforcementResult.SERVICE_UNAVAILABLE) {
            throw new IllegalStateException("quarkus.authzen-enforcer.error-status must be "
                    + EnforcementResult.FORBIDDEN + " or " + EnforcementResult.SERVICE_UNAVAILABLE + ", not " + status);
        }
        return EnforcementPolicy.builder().errorStatus(status).failOpen(config.failOpen()).build();
    }

    // At startup, so that an invalid setting stops the application rather than its first request
    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    @Startup
    ResourceInferrer resourceInferrer(AuthZenEnforcerConfig config) {
        AuthZenEnforcerConfig.ResourceConfig resource = config.resource();
        // An empty type would ask the PDP about {type: "", id: "documents"}, and surrounding spaces would defeat the
        // check that no route infers the same type for a single resource
        String collectionType = resource.collectionType();
        if (collectionType.isBlank() || !collectionType.strip().equals(collectionType)
                || collectionType.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalStateException("quarkus.authzen-enforcer.resource.collection-type must not be blank, start"
                    + " or end with whitespace, or contain control characters");
        }
        if (resource.maxIdLength() <= 0) {
            throw new IllegalStateException("quarkus.authzen-enforcer.resource.max-id-length must be positive, not "
                    + resource.maxIdLength());
        }
        ResourceInferrer.Builder builder = ResourceInferrer.builder()
                .singularize(resource.singularize())
                .maxIdLength(resource.maxIdLength())
                .collectionType(collectionType);
        resource.typeNames().forEach(builder::typeName);
        return builder.build();
    }

    // At startup, so that a malformed claim path stops the application rather than its first request. Quarkus
    // creates the HTTP security policies at startup today, and with them this bean; @Startup does not rely on it.
    @Produces
    @Singleton
    @Reserve
    @Priority(0)
    @Startup
    SubjectResolver subjectResolver(AuthZenEnforcerConfig config) {
        AuthZenEnforcerConfig.SubjectConfig subject = config.subject();
        SubjectResolver.Builder builder = subject.profile() == AuthZenEnforcerConfig.SubjectProfile.KEYCLOAK
                ? SubjectResolver.keycloak()
                : SubjectResolver.claims();
        builder.idClaim(subject.idClaim()).type(subject.type());
        subject.properties().forEach((name, path) -> builder.property(name, claimPath(name, path)));
        return builder.build();
    }

    private static String[] claimPath(String name, String path) {
        String[] members = path.split("\\.", -1);
        for (String member : members) {
            if (member.isBlank()) {
                throw new IllegalStateException("quarkus.authzen-enforcer.subject.properties.\"" + name
                        + "\" must be a claim name or a dotted path of claim names");
            }
        }
        return members;
    }
}
