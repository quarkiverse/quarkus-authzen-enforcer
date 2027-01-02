package io.quarkiverse.authzenenforcer.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.QuarkusExtensionTest;

/** With {@code quarkus-keycloak-authorization} in the application, its configuration gets no warning. */
class PolicyEnforcerExtensionTest {

    private static final String PROPERTY = "quarkus.keycloak.policy-enforcer.paths.ledgers.paths";

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .setForcedDependencies(List.of(
                    Dependency.of("io.quarkus", "quarkus-keycloak-authorization", Version.getVersion())))
            // The extension is there, without a Keycloak server to talk to
            .overrideConfigKey("quarkus.oidc.tenant-enabled", "false")
            .overrideConfigKey(PROPERTY, "/ledgers")
            .setLogRecordPredicate(record -> TestApp.POLICY_ENFORCER_CHECK_LOGGER.equals(record.getLoggerName()))
            .assertLogRecords(records -> assertEquals(List.of(), records));

    @Test
    void startsWithTheConfiguration() {
        assertTrue(ConfigProvider.getConfig().getOptionalValue(PROPERTY, String.class).isPresent());
    }
}
