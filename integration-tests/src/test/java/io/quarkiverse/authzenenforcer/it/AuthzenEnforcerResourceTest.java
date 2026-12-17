package io.quarkiverse.authzenenforcer.it;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
public class AuthzenEnforcerResourceTest {

    @Test
    public void testHelloEndpoint() {
        given()
                .when().get("/authzen-enforcer")
                .then()
                .statusCode(200)
                .body(is("Hello authzen-enforcer"));
    }
}
