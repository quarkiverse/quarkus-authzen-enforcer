package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** metrics.enabled without the extension that it needs fails the build, rather than doing nothing. */
class MetricsWithoutExtensionTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.metrics.enabled", "true")
            .overrideConfigKey("quarkus.micrometer.enabled", "false")
            .assertException(error -> StartupFailures.expectConfiguration(error,
                    "quarkus.authzen-enforcer.metrics.enabled=true needs"));

    @Test
    void failsTheBuild() {
        fail("the application must not build");
    }
}
