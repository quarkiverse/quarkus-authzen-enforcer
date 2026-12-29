package io.quarkiverse.authzenenforcer.it;

import java.time.Duration;
import java.util.Map;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * Open Policy Agent as the AuthZEN PDP, with the configuration and the policy in {@code opa}. OPA itself has no AuthZEN
 * API; the image is the community build <a href="https://github.com/dyokto/opa-authzen-plugin">opa-authzen-plugin</a>,
 * which adds it. The policy reads the roles of the security identity from the subject property {@code roles}.
 */
public class OpaPdpResource implements QuarkusTestResourceLifecycleManager {

    private static final int HTTP_PORT = 8181;

    private GenericContainer<?> opa;

    @Override
    public Map<String, String> start() {
        opa = new GenericContainer<>(ComposeImages.of("ghcr.io/dyokto/opa-authzen-plugin"))
                .withCopyFileToContainer(MountableFile.forClasspathResource("opa/config.yaml"), "/opa/config.yaml")
                .withCopyFileToContainer(MountableFile.forClasspathResource("opa/policy.rego"), "/opa/policy.rego")
                // OPA listens on localhost only by default, which the port mapping does not reach
                .withCommand("run", "--server", "--addr", "0.0.0.0:" + HTTP_PORT,
                        "--config-file", "/opa/config.yaml", "/opa/policy.rego")
                .withExposedPorts(HTTP_PORT)
                // Ready once the plugin runs as well
                .waitingFor(Wait.forHttp("/health?plugins")
                        .forPort(HTTP_PORT)
                        .forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)));
        opa.start();
        return Interop.config(Map.of(
                "quarkus.authzen-enforcer.pdp.url", "http://" + opa.getHost() + ":" + opa.getMappedPort(HTTP_PORT),
                "quarkus.authzen-enforcer.subject.roles.property", "roles"));
    }

    @Override
    public void stop() {
        if (opa != null) {
            opa.stop();
        }
    }
}
