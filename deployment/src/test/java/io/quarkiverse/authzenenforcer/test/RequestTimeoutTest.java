package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** A PDP that answers after the request timeout gives no decision: the request is denied without waiting for it. */
class RequestTimeoutTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.request-timeout", "500ms");

    @Test
    void deniesBeforeTheSlowAnswer() {
        long start = System.nanoTime();

        given().header("Authorization", TestApp.ALICE).get("/documents/slow").then().statusCode(403);

        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        assertTrue(elapsed.compareTo(FakePdp.SLOW) < 0, "denied after " + elapsed);
    }
}
