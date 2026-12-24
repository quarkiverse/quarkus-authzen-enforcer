package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A policy authzen:<name> without values stops the application at startup. */
class UnconfiguredNamedPolicyTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OrderResource.class, FakePdp.class, TestApp.class)))
            .assertException(error -> StartupFailures.expect(error,
                    "The policy authzen:cancel has no values in quarkus.authzen-enforcer.policies.cancel"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
