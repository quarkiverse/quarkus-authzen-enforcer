package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/** The resource configuration: singular types, type names, the collection type and the id length limit. */
class ResourceConfigTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, TenantDocumentResource.class,
                    ReportResource.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.resource.singularize", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.resource.type-names.reports", "statement")
            .overrideConfigKey("quarkus.authzen-enforcer.resource.collection-type", "set")
            .overrideConfigKey("quarkus.authzen-enforcer.resource.max-id-length", "8");

    @BeforeEach
    void clear() {
        FakePdp.clear();
    }

    @Test
    void singularizesTheType() {
        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "document").put("id", "42"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Test
    void aTypeNameWinsOverTheSingularForm() {
        given().header("Authorization", TestApp.ALICE).get("/reports/7").then().statusCode(200);

        assertEquals("statement", FakePdp.onlyRequest().getJsonObject("resource").getString("type"));
    }

    @Test
    void aCollectionHasTheConfiguredType() {
        given().header("Authorization", TestApp.ALICE).get("/documents").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "set").put("id", "document"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Test
    void theParentOfANestedCollectionIsSingularizedToo() {
        given().header("Authorization", TestApp.ALICE).get("/tenants/acme/documents").then().statusCode(200);

        JsonObject resource = FakePdp.onlyRequest().getJsonObject("resource");
        assertEquals("set", resource.getString("type"));
        assertEquals(new JsonObject().put("type", "tenant").put("id", "acme"),
                resource.getJsonObject("properties").getJsonObject("parent"));
    }

    @Test
    void acceptsAnIdAtTheLimit() {
        given().header("Authorization", TestApp.ALICE).get("/documents/12345678").then().statusCode(200);

        assertEquals("12345678", FakePdp.onlyRequest().getJsonObject("resource").getString("id"));
    }

    @Test
    void deniesALongerIdWithoutAskingThePdp() {
        given().header("Authorization", TestApp.ALICE).get("/documents/123456789").then().statusCode(403);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }
}
