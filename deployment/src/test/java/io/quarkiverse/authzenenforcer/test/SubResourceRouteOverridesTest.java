package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.PermissionSpec;
import io.github.authzenenforcer.core.enforce.RouteOverrides;
import io.quarkus.test.QuarkusExtensionTest;

/** An entry for the method of a sub-resource applies, though the startup check cannot tell and says so. */
class SubResourceRouteOverridesTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(SubResourceRouteTest.Folders.class,
                    SubResourceRouteTest.Folder.class, Beans.class, FakePdp.class, TestApp.class)))
            .setLogRecordPredicate(record -> TestApp.ROUTES_CHECK_LOGGER.equals(record.getLoggerName())
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(List.of(
                    "The RouteOverrides bean has values for /folders/{folder}/files/{id}, but no resource method bound to"
                            + " an authzen policy has that route. It has an effect only if it is the route of a"
                            + " sub-resource method, which is not checked at startup"),
                    records.stream().map(record -> record.getMessage()).toList()));

    @Test
    void asksWithTheValuesOfTheRoute() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/folders/7/files/3").then().statusCode(200);

        assertEquals("open", FakePdp.onlyRequest().getJsonObject("action").getString("name"));
    }

    public static class Beans {

        @Produces
        @Singleton
        RouteOverrides routeOverrides() {
            return RouteOverrides.builder()
                    .route("/folders/{folder}/files/{id}", PermissionSpec.builder().action("open").build())
                    .build();
        }
    }
}
