package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;
import io.vertx.core.json.JsonObject;

/**
 * At startup, a collection whose explicit values take its id from the path, or give it the type of a single resource,
 * gets one warning, whether they come from a named policy or from the {@link RouteOverrides} bean. A type of its own,
 * the configured collection type, and values that name a single resource on purpose get none.
 */
class CollectionValuesWarningTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Papers.class, Folders.class, Tenants.class, Beans.class,
                    FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.policies.paper.resource-type", "paper")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.download.action", "read")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.download.resource-type", "paper")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.download.resource-id", "{id}")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.tenant.resource-id", "{tenant}")
            // A collection on a route that cannot be inferred: its type is not the one of a single resource
            .overrideConfigKey("quarkus.authzen-enforcer.policies.notes.action", "list")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.notes.resource-type", "folder-list")
            .overrideConfigKey("quarkus.authzen-enforcer.policies.notes.resource-id", "notes")
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(List.of(
                    sharedType(Folders.class, "archived", "/folders/archived", "folder"),
                    sharedType(Papers.class, "list", "/papers", "paper"),
                    Tenants.class.getName() + "#papers (GET /tenants/{tenant}/papers) takes the id of its collection from"
                            + " the path; callers choose the collection that the PDP is asked about. Use a literal id"),
                    records.stream().map(record -> record.getMessage()).sorted().toList()));

    @Test
    void asksAboutTheCollectionAsAboutASingleResource() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/papers").then().statusCode(200);

        assertEquals(new JsonObject().put("type", "paper").put("id", "papers"),
                FakePdp.onlyRequest().getJsonObject("resource"));
    }

    @Test
    void asksAboutTheCollectionThatTheCallerNames() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/tenants/secrets/papers").then().statusCode(200);

        assertEquals("secrets", FakePdp.onlyRequest().getJsonObject("resource").getString("id"));
    }

    private static String sharedType(Class<?> resource, String method, String route, String type) {
        return resource.getName() + "#" + method + " (GET " + route + ") asks about its collection with the type '" + type
                + "' of a single resource; the PDP cannot tell them apart. Use another type for the collection";
    }

    @Path("/papers")
    @AuthorizationPolicy(name = "authzen:paper")
    public static class Papers {

        @GET
        public String list() {
            return "papers";
        }

        @GET
        @Path("/{id}")
        public String read() {
            return "paper";
        }

        @GET
        @Path("/{id}/download")
        @AuthorizationPolicy(name = "authzen:download")
        public String download() {
            return "content";
        }
    }

    // Its values come from the bean
    @Path("/folders")
    @AuthorizationPolicy(name = "authzen")
    public static class Folders {

        @GET
        public String list() {
            return "folders";
        }

        @GET
        @Path("/{id}")
        public String read() {
            return "folder";
        }

        @GET
        @Path("/archived")
        public String archived() {
            return "archived folders";
        }
    }

    @Path("/")
    public static class Tenants {

        @GET
        @Path("/tenants/{tenant}/papers")
        @AuthorizationPolicy(name = "authzen:tenant")
        public String papers() {
            return "papers";
        }

        @GET
        @Path("/{tenant}/notes")
        @AuthorizationPolicy(name = "authzen:notes")
        public String notes() {
            return "notes";
        }
    }

    public static class Beans {

        @Produces
        @Singleton
        RouteOverrides routeOverrides() {
            return RouteOverrides.builder()
                    .route("/folders", PermissionSpec.builder().resourceType("folder-list").build())
                    .route("/folders/{id}", PermissionSpec.builder().resourceType("folder").build())
                    .route("/folders/archived", PermissionSpec.builder().resourceType("folder").build())
                    .build();
        }
    }
}
