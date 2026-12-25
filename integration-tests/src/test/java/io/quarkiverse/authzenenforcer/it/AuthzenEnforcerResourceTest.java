package io.quarkiverse.authzenenforcer.it;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
@QuarkusTestResource(value = FakePdpResource.class, restrictToAnnotatedClass = true)
public class AuthzenEnforcerResourceTest {

    @Test
    public void permitsWhatThePdpPermits() {
        given().auth().preemptive().basic("alice", "alice")
                .when().get("/documents/42")
                .then().statusCode(200).body(is("read 42"));
    }

    @Test
    public void deniesWhatThePdpDenies() {
        given().auth().preemptive().basic("alice", "alice")
                .when().get("/documents/denied")
                .then().statusCode(403);
    }

    @Test
    public void answersARequestWithoutADecisionWith503() {
        given().auth().preemptive().basic("alice", "alice")
                .when().get("/documents/unavailable")
                .then().statusCode(503);
    }

    @Test
    public void asksWithTheExplicitValuesOfANamedPolicy() {
        given().auth().preemptive().basic("alice", "alice")
                .when().post("/orders/7/cancel")
                .then().statusCode(200).body(is("cancel 7"));
    }

    @Test
    public void deniesWhatThePdpDeniesThroughANamedPolicy() {
        given().auth().preemptive().basic("alice", "alice")
                .when().post("/orders/denied/cancel")
                .then().statusCode(403);
    }

    @Test
    public void rejectsAnAnonymousCaller() {
        given().when().get("/documents/42").then().statusCode(401);
    }
}
