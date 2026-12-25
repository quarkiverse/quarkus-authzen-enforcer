package io.quarkiverse.authzenenforcer.it;

import static io.quarkiverse.authzenenforcer.it.Interop.as;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/**
 * Against Keycloak as the PDP, which knows the roles of its users: alice is an admin, bob an editor, dave has no role.
 * Editors read and update documents, admins also delete them.
 */
@QuarkusTest
@TestProfile(KeycloakInteropTest.Keycloak.class)
public class KeycloakInteropTest {

    /** Starts Keycloak for the tests of this profile. */
    public static class Keycloak implements QuarkusTestProfile {

        @Override
        public List<TestResourceEntry> testResources() {
            return List.of(new TestResourceEntry(KeycloakPdpResource.class));
        }
    }

    @Test
    public void permitsARouteThatThePdpPermits() {
        as("bob").get("/documents/doc-1").then().statusCode(200);
        as("alice").delete("/documents/doc-1").then().statusCode(200);
    }

    @Test
    public void deniesARouteThatThePdpDenies() {
        as("bob").delete("/documents/doc-1").then().statusCode(403);
        as("dave").get("/documents/doc-1").then().statusCode(403);
    }

    @Test
    public void permitsAPermissionCheckOnlyWhenEveryActionIsPermitted() {
        as("bob").get("/permissions/read").then().statusCode(200);
        as("bob").get("/permissions/read-and-update").then().statusCode(200);
        as("bob").get("/permissions/read-and-delete").then().statusCode(403);
        as("dave").get("/permissions/read").then().statusCode(403);
    }
}
