package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkus.test.QuarkusExtensionTest;

/** By default, a request without a decision is answered with 403, like a deny, and is not let through. */
class NoDecisionTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, SingleAttemptClient.class,
                    FakePdp.class, TestApp.class)));

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "unavailable, 403",
            "rejected, 403",
            "denied, 403",
            "42, 200",
    })
    void answersWithTheDefaultStatus(String id, int status) {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/" + id).then().statusCode(status);

        assertEquals(1, FakePdp.requests().size());
    }
}
