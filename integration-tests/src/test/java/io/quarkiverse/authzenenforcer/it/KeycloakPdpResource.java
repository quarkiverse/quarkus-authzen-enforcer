package io.quarkiverse.authzenenforcer.it;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * Keycloak as the AuthZEN PDP, with the realm {@code authzen-demo}. The PEP authenticates with its own client
 * credentials, through the Quarkus OIDC client; the secret is random for each run.
 */
public class KeycloakPdpResource implements QuarkusTestResourceLifecycleManager {

    private static final String REALM = "authzen-demo";
    private static final String SECRET_VARIABLE = "AUTHZEN_PEP_CLIENT_SECRET";
    private static final int HTTP_PORT = 8080;

    private GenericContainer<?> keycloak;

    @Override
    public Map<String, String> start() {
        String secret = randomSecret();
        keycloak = new GenericContainer<>(ComposeImages.of("quay.io/keycloak/keycloak"))
                .withCommand("start-dev", "--features=authzen", "--import-realm")
                .withEnv(SECRET_VARIABLE, secret)
                .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/authzen-demo-realm.json"),
                        "/opt/keycloak/data/import/authzen-demo-realm.json")
                .withExposedPorts(HTTP_PORT)
                // Ready once the realm is imported and the AuthZEN feature serves its metadata
                .waitingFor(Wait.forHttp("/realms/" + REALM + "/.well-known/authzen-configuration")
                        .forPort(HTTP_PORT)
                        .forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(3)));
        keycloak.start();
        String realm = "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(HTTP_PORT) + "/realms/" + REALM;
        return Interop.config(Map.of(
                "quarkus.authzen-enforcer.pdp.url", realm,
                "quarkus.authzen-enforcer.oidc-client.enabled", "true",
                "quarkus.oidc-client.auth-server-url", realm,
                "quarkus.oidc-client.client-id", "authzen-pep",
                "quarkus.oidc-client.credentials.secret", secret));
    }

    private static String randomSecret() {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    @Override
    public void stop() {
        if (keycloak != null) {
            keycloak.stop();
        }
    }
}
