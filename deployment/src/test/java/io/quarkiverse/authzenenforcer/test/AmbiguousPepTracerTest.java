package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.event.ExchangeStart;
import io.github.authzenenforcer.core.event.Operation;
import io.github.authzenenforcer.core.spi.PepTracer;
import io.quarkus.test.QuarkusExtensionTest;

/** The application's tracer together with tracing.enabled fails the application, rather than dropping one of them. */
class AmbiguousPepTracerTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, OwnTracer.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.tracing.enabled", "true")
            .assertException(error -> StartupFailures.expect(error,
                    "The application declares more than one PepTracer bean"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }

    @Singleton
    public static class OwnTracer implements PepTracer {

        @Override
        public CallSpan startCall(Operation<?, ?> operation) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ExchangeSpan startExchange(CallSpan call, ExchangeStart exchange) {
            throw new UnsupportedOperationException();
        }
    }
}
