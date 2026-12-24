package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** Values that use a path parameter the route does not have stop the application at startup. */
class UnknownPolicyVariableTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OrderResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.action", "cancel")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.resource-id", "{order}")
            .assertException(error -> StartupFailures.expect(error,
                    "use the path parameters [order]"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
