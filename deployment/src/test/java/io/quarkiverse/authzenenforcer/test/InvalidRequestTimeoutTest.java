package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** requestTimeout must be positive:A request timeout that is not positive stops the application at startup. */
class InvalidRequestTimeoutTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.request-timeout", "0s")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.pdp.request-timeout=PT0S is invalid"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
