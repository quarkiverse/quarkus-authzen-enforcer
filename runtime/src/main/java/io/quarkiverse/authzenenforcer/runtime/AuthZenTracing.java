package io.quarkiverse.authzenenforcer.runtime;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import io.github.authzenenforcer.opentelemetry.OpenTelemetryTracing;
import io.opentelemetry.api.OpenTelemetry;

/**
 * The spans of authzen-enforcer, registered when {@code quarkus.authzen-enforcer.tracing.enabled} is set and the
 * application has Quarkus OpenTelemetry. The tracer is a {@code PepTracer} bean, which the reserve client uses; it
 * also sends the trace context to the PDP.
 */
@Singleton
public class AuthZenTracing {

    @Produces
    @Singleton
    OpenTelemetryTracing tracer(OpenTelemetry openTelemetry, AuthZenEnforcerConfig config) {
        AuthZenEnforcerConfig.ObservabilityConfig observability = config.observability();
        return OpenTelemetryTracing.builder(openTelemetry)
                .resourceTypeAttribute(observability.resourceType())
                .actionNameAttribute(observability.actionName())
                .build();
    }
}
