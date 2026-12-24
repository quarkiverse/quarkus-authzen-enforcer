package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A resource type of permission checks with surrounding whitespace stops the application at startup. */
class InvalidPermissionResourceTypeTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(PermissionResource.class, DocumentPermission.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.resource-type", "document ")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.permissions.resource-type must not be blank"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
