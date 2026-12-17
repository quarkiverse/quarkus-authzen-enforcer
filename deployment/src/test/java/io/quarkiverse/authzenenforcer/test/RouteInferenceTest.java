package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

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

        String body = onlyBody();
        assertTrue(body.contains("\"resource\":{\"type\":\"documents\",\"id\":\"42\"}"), body);
        assertTrue(body.contains("\"action\":{\"name\":\"read\"}"), body);
        assertTrue(body.contains("\"subject\":{\"type\":\"user\",\"id\":\"alice\"}"), body);
    }

    @Test
    void aDenyOfThePdpIsForbidden() {
        given().header("Authorization", TestApp.ALICE).delete("/documents/denied").then().statusCode(403);

        assertTrue(onlyBody().contains("\"action\":{\"name\":\"delete\"}"));
    }

    @Test
    void infersACollection() {
        given().header("Authorization", TestApp.ALICE).get("/documents").then().statusCode(200);

        String body = onlyBody();
        assertTrue(body.contains("\"type\":\"collection\",\"id\":\"documents\""), body);
        assertTrue(body.contains("\"action\":{\"name\":\"list\"}"), body);
    }

    @Test
    void aNestedCollectionCarriesItsParentFromTheClassTemplate() {
        given().header("Authorization", TestApp.ALICE).get("/tenants/acme/documents").then().statusCode(200);

        String body = onlyBody();
        // The member order of a JSON object carries no meaning
        assertTrue(
                body.matches(".*\"parent\":\\{(\"type\":\"tenants\",\"id\":\"acme\"|\"id\":\"acme\",\"type\":\"tenants\")}.*"),
                body);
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

        assertTrue(onlyBody().contains("\"id\":\"a b\""));
    }

    @Test
    void readsATemplateWithARegularExpression() {
        given().header("Authorization", TestApp.ALICE).get("/reports/7").then().statusCode(200);

        assertTrue(onlyBody().contains("\"resource\":{\"type\":\"reports\",\"id\":\"7\"}"));
    }

    @Test
    void enforcesANonBlockingResourceMethod() {
        given().header("Authorization", TestApp.ALICE).get("/reports/denied/summary").then().statusCode(403);

        assertTrue(onlyBody().contains("\"id\":\"denied\""));
    }

    @Test
    void rejectsAnAnonymousCallerWithoutAskingThePdp() {
        given().get("/documents/42").then().statusCode(401);

        assertTrue(FakePdp.bodies().isEmpty(), FakePdp.bodies().toString());
    }

    private static String onlyBody() {
        assertEquals(1, FakePdp.bodies().size(), FakePdp.bodies().toString());
        return FakePdp.bodies().get(0);
    }
}
