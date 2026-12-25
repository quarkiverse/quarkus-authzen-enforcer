package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

/** The readiness check is up while the client works, without calling the PDP for the probe. */
class ReadinessCheckTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.health.enabled", "true");

    @Test
    void isUpWithoutCallingThePdp() {
        FakePdp.clear();

        given().get("/q/health/ready").then().statusCode(200)
                .body("checks.name", hasItem("authzen"))
                .body("checks.find { it.name == 'authzen' }.status", is("UP"));

        assertEquals(List.of(), FakePdp.paths());
    }
}
