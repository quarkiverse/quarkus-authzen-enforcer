package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A property timeout that is not positive stops the application at startup, with or without a loader. */
class InvalidPropertyTimeoutTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.property-timeout", "0s")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.resource.property-timeout=PT0S is invalid"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
