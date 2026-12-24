package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** Permission checks without a resource type stop the application at startup. */
class MissingPermissionResourceTypeTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(PermissionResource.class, DocumentPermission.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.permissions.enabled=true needs quarkus.authzen-enforcer.permissions.resource-type"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
