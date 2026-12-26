package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.enforce.SubjectResolver;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * An {@link Error} of a bean of the application, such as a missing class, passes the enforcer, which turns only
 * exceptions into results. The route policy and the permission check still deny, without asking the PDP, and log the
 * type of the error only.
 */
class FailedEnforcementTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, PermissionResource.class,
                    DocumentPermission.class, Resolvers.class, FakePdp.class, TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.enabled", "true")
            .overrideConfigKey("quarkus.authzen-enforcer.permissions.resource-type", "document")
            // Not the startup warnings for the routes of the test resources
            .setLogRecordPredicate(record -> record.getLoggerName().startsWith("io.quarkiverse.authzenenforcer")
                    && !record.getLoggerName().equals(TestApp.ROUTES_CHECK_LOGGER)
                    && record.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> assertEquals(
                    List.of("The authzen permission check failed with java.lang.NoClassDefFoundError. Denied",
                            "The authzen policy failed with java.lang.NoClassDefFoundError. Denied"),
                    records.stream().map(record -> String.format(record.getMessage(), record.getParameters())).sorted()
                            .toList()));

    @Test
    void deniesARouteWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/documents/42").then().statusCode(403);

        assertEquals(List.of(), FakePdp.paths());
    }

    @Test
    void deniesAPermissionWithoutAskingThePdp() {
        FakePdp.clear();

        given().header("Authorization", TestApp.ALICE).get("/permissions/read").then().statusCode(403);

        assertEquals(List.of(), FakePdp.paths());
    }

    @Singleton
    public static class Resolvers {

        @Produces
        @Singleton
        SubjectResolver subjects() {
            return claims -> {
                throw new NoClassDefFoundError("com/example/Missing");
            };
        }
    }
}
