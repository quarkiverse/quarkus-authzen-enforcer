package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class OptionsEnforcementTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DescriberResource.class, DocumentResource.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.http.cors.enabled", "true")
            .overrideConfigKey("quarkus.http.cors.origins", "https://app.example");

    @BeforeEach
    void clear() {
        FakePdp.clear();
        System.clearProperty(DescriberResource.CALLS);
    }

    @Test
    void refusesAnOptionsHandlerWithoutAskingThePdp() {
        given().header("Authorization", TestApp.ALICE).options("/describers/7").then().statusCode(403);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
        assertEquals(0, Integer.getInteger(DescriberResource.CALLS, 0));
    }

    @Test
    void letsACorsPreflightThroughWithoutAskingThePdp() {
        given().header("Origin", "https://app.example").header("Access-Control-Request-Method", "GET")
                .options("/describers/7")
                .then().statusCode(200).header("Access-Control-Allow-Origin", "https://app.example");

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
        assertEquals(0, Integer.getInteger(DescriberResource.CALLS, 0));
    }

    @Test
    void asksThePdpAboutTheRequestThatFollowsThePreflight() {
        given().header("Authorization", TestApp.ALICE).header("Origin", "https://app.example").get("/describers/7")
                .then().statusCode(200).header("Access-Control-Allow-Origin", "https://app.example")
                .body(containsString("read 7"));

        assertEquals("read", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Test
    void letsQuarkusAnswerOptionsOfARouteWithoutAnOptionsMethod() {
        given().header("Authorization", TestApp.ALICE).options("/documents/42")
                .then().statusCode(200).header("Allow", containsString("GET"));

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }
}
