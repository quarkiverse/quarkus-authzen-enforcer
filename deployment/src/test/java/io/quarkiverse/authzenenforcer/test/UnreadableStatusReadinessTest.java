package io.quarkiverse.authzenenforcer.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.github.authzenenforcer.core.client.AuthZenClient;
import io.quarkus.test.QuarkusExtensionTest;

/** The readiness check is down, not an error, when the client of the application fails to report its state. */
class UnreadableStatusReadinessTest {

    @RegisterExtension
    static final QuarkusExtensionTest app = TestApp.withPdpAndUsers(new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(DocumentResource.class, ClientProducer.class, FakePdp.class,
                    TestApp.class)))
            .overrideConfigKey("quarkus.authzen-enforcer.health.enabled", "true");

    @Test
    void isDownWithoutTheFailure() {
        given().get("/q/health/ready").then().statusCode(503)
                .body("checks.find { it.name == 'authzen' }.status", is("DOWN"))
                .body("checks.find { it.name == 'authzen' }.data", nullValue());
    }

    @Singleton
    public static class ClientProducer {

        @Produces
        @Singleton
        AuthZenClient client(@ConfigProperty(name = "quarkus.authzen-enforcer.pdp.url") String pdpUrl) {
            AuthZenClient client = AuthZenClient.builder().pdpUrl(pdpUrl).build();
            return (AuthZenClient) Proxy.newProxyInstance(AuthZenClient.class.getClassLoader(),
                    new Class<?>[] { AuthZenClient.class }, (proxy, method, arguments) -> {
                        if (method.getName().equals("status")) {
                            throw new IllegalStateException("no state");
                        }
                        try {
                            return method.invoke(client, arguments);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    });
        }
    }
}
