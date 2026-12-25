package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.function.BooleanSupplier;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.micrometer.AuthZenClientMetrics;
import io.github.authzenenforcer.micrometer.EnforcerMetrics;
import io.github.authzenenforcer.micrometer.MicrometerPepListener;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkus.test.QuarkusExtensionTest;

/** With metrics enabled, the client and the enforcer record their meters in the registries of Quarkus Micrometer. */
class MetricsTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, Registry.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.metrics.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.observability.action-name", "true");

    @Inject
    SimpleMeterRegistry registry;

    @Test
    void recordsTheCallsAndTheEnforcements() {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        // Listeners get their events on threads of their own
        await(() -> !registry.find(MicrometerPepListener.ENFORCEMENTS).meters().isEmpty());
        await(() -> !registry.find(MicrometerPepListener.CALLS).tag("action.name", "read").meters().isEmpty());
    }

    @Test
    void bindsTheCountersOfDroppedEvents() {
        assertFalse(registry.find(AuthZenClientMetrics.LISTENER_DROPPED).meters().isEmpty());
        assertFalse(registry.find(EnforcerMetrics.LISTENER_DROPPED).meters().isEmpty());
    }

    private static void await(BooleanSupplier condition) {
        Instant end = Instant.now().plus(WAIT);
        while (!condition.getAsBoolean()) {
            assertTrue(Instant.now().isBefore(end), "not recorded in time");
            Thread.onSpinWait();
        }
    }

    @Singleton
    public static class Registry {

        @Produces
        @Singleton
        SimpleMeterRegistry registry() {
            return new SimpleMeterRegistry();
        }
    }
}
