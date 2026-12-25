package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** After a failed metadata refresh, the readiness check is down. */
class UnreachablePdpReadinessTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.health.enabled", "true")
            // Port 1 refuses connections: the metadata cannot be read
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.url", "http://127.0.0.1:1")
            .overrideConfigKey("quarkus.authzen-enforcer.pdp.max-retries", "0");

    @Test
    void isDownAfterAFailedMetadataRefresh() {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(403);

        given().get("/q/health/ready").then().statusCode(503)
                .body("checks.find { it.name == 'authzen' }.status", is("DOWN"))
                // The state of the client is for the metrics, not for any caller of the health endpoint
                .body("checks.find { it.name == 'authzen' }.data", nullValue());
    }
}
