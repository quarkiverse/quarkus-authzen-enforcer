package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** maxRetries must be between 0 and 10:A maximum of retries above 10 stops the application at startup. */
class InvalidMaxRetriesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.max-retries", "11")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.pdp.max-retries=11 is invalid"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
