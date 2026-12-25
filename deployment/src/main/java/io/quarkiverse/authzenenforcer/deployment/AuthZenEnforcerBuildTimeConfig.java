package io.quarkiverse.authzenenforcer.deployment;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/** Build-time configuration of the AuthZEN enforcer. */
@ConfigMapping(prefix = "quarkus.authzen-enforcer")
@ConfigRoot(phase = ConfigPhase.BUILD_TIME)
public interface AuthZenEnforcerBuildTimeConfig {

    /**
     * Whether to record the meters of the client and the enforcer with Quarkus Micrometer: the calls to the PDP and
     * their outcome, the attempts, the circuit breaker, the metadata refreshes, the enforcement results, and the events
     * that listeners did not get. Needs the {@code quarkus-micrometer} extension.
     *
     * @return whether meters are recorded
     */
    @WithName("metrics.enabled")
    @WithDefault("false")
    boolean metricsEnabled();

    /**
     * Whether to create spans for the calls to the PDP with Quarkus OpenTelemetry, and to send the trace context to the
     * PDP. Needs the {@code quarkus-opentelemetry} extension with tracing enabled.
     *
     * @return whether spans are created
     */
    @WithName("tracing.enabled")
    @WithDefault("false")
    boolean tracingEnabled();

    /**
     * Whether to add the readiness check {@code authzen}. It reads the state of the client and does not call the PDP:
     * it is down while the circuit breaker of the Authorization API is open or after a failed metadata refresh. Needs
     * the {@code quarkus-smallrye-health} extension.
     *
     * @return whether the readiness check is added
     */
    @WithName("health.enabled")
    @WithDefault("false")
    boolean healthEnabled();
}
