package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** connectTimeout must be positive:A connect timeout that is not positive stops the application at startup. */
class InvalidConnectTimeoutTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.connect-timeout", "-1s")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.pdp.connect-timeout=PT-1S is invalid"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
