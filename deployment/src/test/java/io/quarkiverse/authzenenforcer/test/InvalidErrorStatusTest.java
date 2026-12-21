package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** An error status other than 403 or 503 stops the application at startup. */
class InvalidErrorStatusTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.error-status", "500")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.error-status must be 403 or 503, not 500"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
