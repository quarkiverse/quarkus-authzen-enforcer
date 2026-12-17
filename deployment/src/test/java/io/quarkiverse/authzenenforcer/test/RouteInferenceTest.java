package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

class RouteInferenceTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, TenantDocumentResource.class,
                    ReportResource.class, FakePdp.class, TestApp.class)));

    @BeforeEach
    void clear() {
        FakePdp.clear();
    }

    @Test
    void readsTheResourceFromTheRouteTemplateAndThePathParameter() {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals(new JsonObject().put("type", "documents").put("id", "42"), request.getJsonObject("resource"));
        assertEquals("read", request.getJsonObject("action").getString("name"));
        assertEquals(new JsonObject().put("type", "user").put("id", "alice"), request.getJsonObject("subject"));
    }

    @Test
    void aDenyOfThePdpIsForbidden() {
        given().header("Authorization", TestApp.ALICE).delete("/documents/denied").then().statusCode(403);

        assertEquals("delete", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    @Test
    void infersACollection() {
        given().header("Authorization", TestApp.ALICE).get("/documents").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        JsonObject resource = request.getJsonObject("resource");
        assertEquals("collection", resource.getString("type"));
        assertEquals("documents", resource.getString("id"));
        assertEquals("list", request.getJsonObject("action").getString("name"));
    }

    @Test
    void aNestedCollectionCarriesItsParentFromTheClassTemplate() {
        given().header("Authorization", TestApp.ALICE).get("/tenants/acme/documents").then().statusCode(200);

        JsonObject properties = FakePdp.onlyRequest().getJsonObject("resource").getJsonObject("properties");
        assertEquals(new JsonObject().put("type", "tenants").put("id", "acme"), properties.getJsonObject("parent"));
    }

    @Test
    void refusesAPostToAnActionSegmentWithoutAskingThePdp() {
        given().header("Authorization", TestApp.ALICE).post("/documents/42/cancel").then().statusCode(403);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }

    @Test
    void decodesThePathParameter() {
        given().header("Authorization", TestApp.ALICE).urlEncodingEnabled(false).get("/documents/a%20b")
                .then().statusCode(200);

        assertEquals("a b", FakePdp.onlyRequest().getJsonObject("resource").getString("id"));
    }

    @Test
    void readsATemplateWithARegularExpression() {
        given().header("Authorization", TestApp.ALICE).get("/reports/7").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "reports").put("id", "7"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Test
    void enforcesANonBlockingResourceMethod() {
        given().header("Authorization", TestApp.ALICE).delete("/reports/denied").then().statusCode(403);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals(new JsonObject().put("type", "reports").put("id", "denied"), request.getJsonObject("resource"));
        assertEquals("delete", request.getJsonObject("action").getString("name"));
    }

    @Test
    void rejectsAnAnonymousCallerWithoutAskingThePdp() {
        given().get("/documents/42").then().statusCode(401);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }

}
