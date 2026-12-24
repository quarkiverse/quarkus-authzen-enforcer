package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** Values of a policy that nothing is bound to stop the application at startup. */
class UnusedPolicyValuesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OrderResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.action", "cancel")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancl.action", "cancel")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.policies has values for [cancl]"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
