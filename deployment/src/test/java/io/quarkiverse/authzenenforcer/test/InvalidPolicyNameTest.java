package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A name after authzen: that cannot be a configuration key fails the build. */
class InvalidPolicyNameTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(BadPolicyNameResource.class, FakePdp.class, TestApp.class)))
            .assertException(error -> StartupFailures.expect(error,
                    "the name after authzen: must consist of letters, digits"));

    @Test
    void failsTheBuild() {
        fail("the application must not be built");
    }
}
