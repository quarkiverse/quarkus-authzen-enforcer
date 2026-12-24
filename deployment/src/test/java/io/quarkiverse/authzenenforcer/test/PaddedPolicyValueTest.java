package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A value with surrounding whitespace stops the application at startup. */
class PaddedPolicyValueTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OrderResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.action", "cancel ")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.policies.cancel.action must not be blank"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
