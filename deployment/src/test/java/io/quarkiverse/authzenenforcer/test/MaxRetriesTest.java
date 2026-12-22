package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A request that the PDP answers with 503 is repeated as often as the configured maximum of retries. */
class MaxRetriesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.max-retries", "2");

    @Test
    void repeatsAnUnavailablePdpTwice() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/unavailable").then().statusCode(403);

        assertEquals(3, FakePdp.requests().size());
    }
}
