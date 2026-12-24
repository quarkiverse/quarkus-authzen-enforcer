package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/**
 * A resource class or method bound to {@code authzen:<name>} is asked about with the explicit values of
 * {@code quarkus.authzen-enforcer.policies.<name>}, each replacing only its own part of the inferred request.
 */
class NamedPolicyTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(OrderResource.class, InvoiceResource.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.action", "cancel")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.resource-type", "order")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.resource-id", "{id}")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.resource-properties.channel", "web")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.cancel.context.order", "{id}")
            // An explicit type and id on a route that cannot be inferred name a single resource: list is explicit
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoices.action", "list")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoices.resource-type", "collection")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoices.resource-id", "invoices")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoices.resource-properties.tenant", "{tenant}")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoice.resource-type", "invoice")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.invoice.resource-id", "{id}")
            .setLogRecordPredicate(record -> record.getLoggerName().equals(TestApp.ROUTES_CHECK_LOGGER)
                    && record.getLevel().intValue() >= java.util.logging.Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(0, records.size(), "startup warnings: " + records));

    @Test
    void asksWithTheExplicitValuesOfAMethod() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).post("/orders/7/cancel").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("cancel", request.getJsonObject("action").getString("name"));
        assertEquals(new JsonObject().put("type", "order").put("id", "7")
                .put("properties", new JsonObject().put("channel", "web")), request.getJsonObject("resource"));
        assertEquals(new JsonObject().put("order", "7"), request.getJsonObject("context"));
    }

    @Test
    void asksWithTheExplicitValuesOfAClass() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/acme/invoices").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("list", request.getJsonObject("action").getString("name"));
        JsonObject resource = request.getJsonObject("resource");
        assertEquals("collection", resource.getString("type"));
        assertEquals("invoices", resource.getString("id"));
        assertEquals("acme", resource.getJsonObject("properties").getString("tenant"));
    }

    @Test
    void aMethodBindingReplacesTheBindingOfItsClass() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/acme/invoices/9").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("read", request.getJsonObject("action").getString("name"));
        assertEquals("invoice", request.getJsonObject("resource").getString("type"));
        assertEquals("9", request.getJsonObject("resource").getString("id"));
    }

    @Test
    void thePolicyWithoutValuesStillInfers() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/orders/7").then().statusCode(200);

        JsonObject request = FakePdp.onlyRequest();
        assertEquals("read", request.getJsonObject("action").getString("name"));
        assertEquals(new JsonObject().put("type", "orders").put("id", "7"), request.getJsonObject("resource"));
    }

    @Test
    void deniesAPathParameterThatIsNotAValidIdWithoutAskingThePdp() {
        FakePdp.clear();

        given().urlEncodingEnabled(false).header("Authorization", TestApp.ALICE).post("/orders/a%0Ab/cancel").then()
                .statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }

    @Test
    void deniesAnInvalidPathParameterOfARouteThatCannotBeInferred() {
        FakePdp.clear();

        given().urlEncodingEnabled(false).header("Authorization", TestApp.ALICE).get("/acme/invoices/a%0Ab").then()
                .statusCode(403);
        given().urlEncodingEnabled(false).header("Authorization", TestApp.ALICE).get("/ac%0Ame/invoices").then()
                .statusCode(403);

        assertEquals(0, FakePdp.requests().size());
    }

    @Test
    void challengesAnAnonymousCallerWithoutAskingThePdp() {
        FakePdp.clear();

        given().post("/orders/7/cancel").then().statusCode(401);

        assertEquals(0, FakePdp.requests().size());
    }
}
