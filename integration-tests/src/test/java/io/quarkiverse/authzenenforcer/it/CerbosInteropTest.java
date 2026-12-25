package io.quarkiverse.authzenenforcer.it;

import static io.quarkiverse.authzenenforcer.it.Interop.as;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/**
 * Against Cerbos as the PDP, which takes the roles from the request: the roles of the security identity (alice admin,
 * bob editor, dave none) go into the subject property cerbos.roles. Every role reads documents, only admins delete
 * them.
 */
@QuarkusTest
@TestProfile(CerbosInteropTest.Cerbos.class)
public class CerbosInteropTest {

    /** Starts Cerbos for the tests of this profile. */
    public static class Cerbos implements QuarkusTestProfile {

        @Override
        public List<TestResourceEntry> testResources() {
            return List.of(new TestResourceEntry(CerbosPdpResource.class));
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
    public void permitsAPermissionCheckOnlyWhenEveryActionIsPermitted() {
        as("bob").get("/permissions/read").then().statusCode(200);
        as("alice").get("/permissions/read-and-delete").then().statusCode(200);
        as("bob").get("/permissions/read-and-delete").then().statusCode(403);
        as("dave").get("/permissions/read").then().statusCode(403);
    }
}
