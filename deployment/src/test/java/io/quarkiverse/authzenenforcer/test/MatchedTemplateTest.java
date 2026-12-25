package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Application;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.UriInfo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.vertx.http.security.AuthorizationPolicy;

/**
 * The template that the startup check uses for a route is the template that Quarkus REST reports at request time,
 * with the HTTP root path and the application path, a regular expression in a variable, a class path of "/" and a
 * method without a path of its own.
 */
class MatchedTemplateTest {

    private static final List<String> CHECKED = new CopyOnWriteArrayList<>();

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Api.class, Shapes.class, Root.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.http.root-path", "/base/")
            .overrideConfigKey("quarkus.log.category.\"io.quarkiverse.authzenenforcer.runtime\".level", "DEBUG")
            .overrideConfigKey("quarkus.log.category.\"io.quarkiverse.authzenenforcer.runtime\".min-level", "DEBUG")
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.FINE.intValue())
            .assertLogRecords(records -> {
                List<String> messages = records.stream().map(record -> record.getMessage()).toList();
                messages.forEach(message -> assertTrue(message.startsWith("Checked "), message));
                // Every route was checked, and none warned about
                assertEquals(4, messages.size(), messages.toString());
                // Each with the request that it is inferred to, its path variable as a placeholder
                for (Map.Entry<String, String> route : Map.of(
                        "Shapes#read", "GET /base/api/shapes/{id}): RoutePreview{EVALUATE, action=read,"
                                + " resource=shapes:{id}}",
                        "Shapes#numbered", "GET /base/api/shapes/numbered/{id: [0-9]+}): RoutePreview{EVALUATE,"
                                + " action=read, resource=numbered:{id}}",
                        "Shapes#list", "GET /base/api/shapes): RoutePreview{EVALUATE, action=list,"
                                + " resource=collection:shapes, collection}",
                        "Root#child", "GET /base/api/children/{id}): RoutePreview{EVALUATE, action=read,"
                                + " resource=children:{id}}")
                        .entrySet()) {
                    String line = "Checked " + MatchedTemplateTest.class.getName() + "$" + route.getKey() + " ("
                            + route.getValue();
                    assertTrue(messages.contains(line), line + " not in " + messages);
                }
            });

    @Test
    void checksTheTemplatesThatRequestsReport() {
        assertEquals("/base/api/shapes/{id}", template("/api/shapes/7"));
        assertEquals("/base/api/shapes/numbered/{id: [0-9]+}", template("/api/shapes/numbered/7"));
        assertEquals("/base/api/shapes", template("/api/shapes"));
        assertEquals("/base/api/children/{id}", template("/api/children/7"));
    }

    // The test sets the base path of RestAssured to the HTTP root path
    private static String template(String path) {
        return given().header("Authorization", TestApp.ALICE).get(path).then().statusCode(200).extract().asString();
    }

    @ApplicationPath("api/")
    public static class Api extends Application {
    }

    @Path("shapes/")
    @AuthorizationPolicy(name = "authzen")
    public static class Shapes {

        @GET
        @Path("{id}")
        public String read(@Context UriInfo uriInfo) {
            return uriInfo.getMatchedResourceTemplate();
        }

        @GET
        @Path("/numbered/{id: [0-9]+}")
        public String numbered(@Context UriInfo uriInfo) {
            return uriInfo.getMatchedResourceTemplate();
        }

        @GET
        public String list(@Context UriInfo uriInfo) {
            return uriInfo.getMatchedResourceTemplate();
        }
    }

    @Path("/")
    public static class Root {

        @GET
        @Path("children/{id}")
        @AuthorizationPolicy(name = "authzen")
        public String child(@Context UriInfo uriInfo) {
            return uriInfo.getMatchedResourceTemplate();
        }
    }
}
