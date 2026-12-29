package io.quarkiverse.authzenenforcer.it;

import static io.quarkiverse.authzenenforcer.it.Interop.as;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/**
 * Against Open Policy Agent as the PDP, which takes the roles from the request: the roles of the security identity
 * (alice admin, bob editor, dave none) go into the subject property roles. Every role reads documents, only admins
 * delete them, and only editors cancel orders.
 */
@QuarkusTest
@TestProfile(OpaInteropTest.Opa.class)
public class OpaInteropTest {

    /** Starts OPA for the tests of this profile. */
    public static class Opa implements QuarkusTestProfile {

        @Override
        public List<TestResourceEntry> testResources() {
            return List.of(new TestResourceEntry(OpaPdpResource.class));
        }
    }

    @Test
    public void permitsARouteThatThePdpPermits() {
        as("bob").get("/documents/doc-1").then().statusCode(200);
        as("alice").delete("/documents/doc-1").then().statusCode(200);
    }

    @Test
    public void deniesARouteThatThePdpDeniesForTheRolesOfTheCaller() {
        as("bob").delete("/documents/doc-1").then().statusCode(403);
        as("dave").get("/documents/doc-1").then().statusCode(403);
    }

    @Test
    public void asksWithTheExplicitValuesOfANamedPolicy() {
        as("bob").post("/orders/7/cancel").then().statusCode(200);
        as("alice").post("/orders/7/cancel").then().statusCode(403);
    }

    @Test
    public void permitsAPermissionCheckOnlyWhenEveryActionIsPermitted() {
        as("bob").get("/permissions/read").then().statusCode(200);
        as("alice").get("/permissions/read-and-delete").then().statusCode(200);
        as("bob").get("/permissions/read-and-delete").then().statusCode(403);
        as("dave").get("/permissions/read").then().statusCode(403);
    }
}
