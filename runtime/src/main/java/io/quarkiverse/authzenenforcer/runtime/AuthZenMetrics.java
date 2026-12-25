package io.quarkiverse.authzenenforcer.runtime;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.github.authzenenforcer.core.enforce.Enforcer;
import io.github.authzenenforcer.micrometer.AuthZenClientMetrics;
import io.github.authzenenforcer.micrometer.EnforcerMetrics;
import io.github.authzenenforcer.micrometer.MicrometerPepListener;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.quarkus.runtime.StartupEvent;

/**
 * The meters of authzen-enforcer, registered when {@code quarkus.authzen-enforcer.metrics.enabled} is set and the
 * application has Quarkus Micrometer. The listener is a {@code PepListener} bean, so the reserve client and enforcer
 * report to it; the counters of dropped listener events are bound to the client and the enforcer beans, whichever
 * produced them.
 */
@Singleton
public class AuthZenMetrics {

    @Produces
    @Singleton
    MicrometerPepListener listener(MeterRegistry registry, AuthZenEnforcerConfig config) {
        AuthZenEnforcerConfig.ObservabilityConfig observability = config.observability();
        return MicrometerPepListener.builder(registry)
                .resourceTypeTag(observability.resourceType())
                .actionNameTag(observability.actionName())
                .build();
    }

    void bind(@Observes StartupEvent event, MeterRegistry registry, Instance<AuthZenClient> client,
            Instance<Enforcer> enforcer) {
        // Resolved, not injected: an ambiguous bean of the application fails where it is used, as without metrics
        new AuthZenClientMetrics(client.get(), Tags.empty()).bindTo(registry);
        new EnforcerMetrics(enforcer.get(), Tags.empty()).bindTo(registry);
    }
}
