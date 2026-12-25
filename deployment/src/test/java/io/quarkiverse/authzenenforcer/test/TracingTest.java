package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.opentelemetry.OpenTelemetryTracing;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * With tracing enabled, the calls to the PDP are spans in the trace of the request, and the PDP gets the trace
 * context.
 */
class TracingTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, Exporter.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.tracing.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.observability.resource-type", "true")
            .overrideConfigKey("quarkus.otel.sdk.disabled", "false")
            .overrideConfigKey("quarkus.otel.metrics.enabled", "false")
            .overrideConfigKey("quarkus.otel.logs.enabled", "false")
            .overrideConfigKey("quarkus.otel.bsp.schedule.delay", "50ms");

    @Inject
    InMemorySpanExporter spans;

    @Test
    void tracesTheCallToThePdpInTheTraceOfTheRequest() {
        spans.reset();
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        SpanData server = await(span -> span.getKind() == SpanKind.SERVER);
        SpanData call = await(span -> span.getInstrumentationScopeInfo().getName()
                .equals(OpenTelemetryTracing.INSTRUMENTATION_NAME)
                && span.getParentSpanContext().equals(
                        server.getSpanContext()));
        assertEquals("documents", call.getAttributes().get(AttributeKey.stringKey("authzen.resource.type")));
        String traceparent = FakePdp.requests().get(0).traceparent();
        assertNotNull(traceparent, "no trace context sent to the PDP");
        assertTrue(traceparent.contains(server.getTraceId()), traceparent);
    }

    private SpanData await(java.util.function.Predicate<SpanData> match) {
        Instant end = Instant.now().plus(WAIT);
        while (true) {
            List<SpanData> finished = spans.getFinishedSpanItems();
            Optional<SpanData> found = finished.stream().filter(match).findFirst();
            if (found.isPresent()) {
                return found.get();
            }
            assertTrue(Instant.now().isBefore(end), "no such span in " + finished);
            Thread.onSpinWait();
        }
    }

    @Singleton
    public static class Exporter {

        @Produces
        @Singleton
        InMemorySpanExporter exporter() {
            return InMemorySpanExporter.create();
        }
    }
}
