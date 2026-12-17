package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A role prefix without the property to write the roles to stops the application at startup. */
class RolePrefixWithoutPropertyTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.prefix", "app-")
            .assertException(error -> StartupFailures.expect(error,
                    "quarkus.authzen-enforcer.subject.roles.prefix needs"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
