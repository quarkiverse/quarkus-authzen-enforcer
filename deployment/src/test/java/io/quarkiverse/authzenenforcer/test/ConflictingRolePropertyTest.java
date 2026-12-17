package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A subject property set both from a claim and from the roles stops the application at startup. */
class ConflictingRolePropertyTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.subject.properties.roles", "realm_access.roles")
            .overrideConfigKey("quarkus.authzen-enforcer.subject.roles.property", "roles")
            .assertException(error -> StartupFailures.expect(error, "choose one"));

    @Test
    void failsTheApplication() {
        fail("the application must not start");
    }
}
