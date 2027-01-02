package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/**
 * Configuration of {@code quarkus-keycloak-authorization} without that extension gets one warning at startup, with the
 * name of a property and not its value: the path that it protected is open.
 */
class PolicyEnforcerConfigWarningTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Ledgers.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.keycloak.policy-enforcer.paths.ledgers.paths", "/ledgers")
            .overrideRuntimeConfigKey("quarkus.keycloak.policy-enforcer.paths.ledgers.enforcement-mode", "ENFORCING")
            .setLogRecordPredicate(record -> TestApp.POLICY_ENFORCER_CHECK_LOGGER.equals(record.getLoggerName()))
            .assertLogRecords(records -> assertEquals(
                    List.of("WARN 'quarkus.keycloak.policy-enforcer.paths.ledgers.enforcement-mode' and 1 more are"
                            + " configured but 'quarkus-keycloak-authorization' is not present; endpoints that only this"
                            + " configuration protected may be open. Protect them with annotations and remove it"),
                    records.stream().map(record -> record.getLevel() + " " + record.getMessage()).toList()));

    @Test
    void leavesThePathOpen() {
        given().get("/ledgers").then().statusCode(200);
    }

    @Path("/ledgers")
    public static class Ledgers {

        @GET
        public String list() {
            return "ledgers";
        }
    }
}
