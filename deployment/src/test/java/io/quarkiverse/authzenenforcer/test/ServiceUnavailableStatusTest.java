package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkus.test.QuarkusExtensionTest;

/**
 * With error status 503, a request without a decision is answered with 503, for an anonymous caller too; a deny and
 * an unauthenticated caller keep their statuses.
 */
class ServiceUnavailableStatusTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, SingleAttemptClient.class,
                    FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.error-status", "503");

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "unavailable, 503",
            "rejected, 503",
            "denied, 403",
            "42, 200",
    })
    void answersARequestWithoutADecisionWith503(String id, int status) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/" + id).then().statusCode(status);

        assertEquals(1, FakePdp.requests().size());
    }

    @Test
    void challengesAnAnonymousCallerWithoutAskingThePdp() {
        FakePdp.clear();

        given().get("/documents/unavailable").then().statusCode(401);

        assertEquals(0, FakePdp.requests().size());
    }
}
