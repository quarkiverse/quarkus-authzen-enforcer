package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkus.test.QuarkusExtensionTest;

/** With error status 503, a permission check without a decision is answered with 503; a deny keeps 403. */
class PermissionCheckStatusTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(
                    jar -> jar.addClasses(PermissionResource.class, DocumentPermission.class, SingleAttemptClient.class,
                            FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.error-status", "503")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.resource-type", "document");

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "unavailable, 503",
            "unavailable-reactive, 503",
            "denied, 403",
            "read, 200",
    })
    void answersACheckWithoutADecisionWith503(String path, int status) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/" + path).then().statusCode(status);

        assertEquals(1, FakePdp.requests().size());
    }
}
