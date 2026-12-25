package io.quarkiverse.authzenenforcer.it;

import java.time.Duration;
import java.util.Map;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * Cerbos as the AuthZEN PDP, with the policy of {@code cerbos/document.yaml}. Cerbos takes the roles of the principal
 * from the flat subject property {@code cerbos.roles}, where the roles of the security identity go.
 */
public class CerbosPdpResource implements QuarkusTestResourceLifecycleManager {

    private static final int HTTP_PORT = 3592;

    private GenericContainer<?> cerbos;

    @Override
    public Map<String, String> start() {
        cerbos = new GenericContainer<>(ComposeImages.of("ghcr.io/cerbos/cerbos"))
                // Cerbos reads the policies in /policies without further configuration
                .withCopyFileToContainer(MountableFile.forClasspathResource("cerbos/document.yaml"),
                        "/policies/document.yaml")
                .withExposedPorts(HTTP_PORT)
                // Ready once the policies are loaded and the HTTP API answers
                .waitingFor(Wait.forHttp("/_cerbos/health")
                        .forPort(HTTP_PORT)
                        .forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)));
        cerbos.start();
        return Interop.config(Map.of(
                "quarkus.authzen-enforcer.pdp.url", "http://" + cerbos.getHost() + ":" + cerbos.getMappedPort(HTTP_PORT),
                "quarkus.authzen-enforcer.subject.roles.property", "cerbos.roles"));
    }

    @Override
    public void stop() {
        if (cerbos != null) {
            cerbos.stop();
        }
    }
}
