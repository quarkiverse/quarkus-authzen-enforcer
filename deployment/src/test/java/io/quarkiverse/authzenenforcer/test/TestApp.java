package io.quarkiverse.authzenenforcer.test;

import java.util.UUID;

import io.quarkus.test.QuarkusExtensionTest;

/**
 * The configuration that the tests share: the fake PDP and the users of basic authentication, without the Keycloak
 * dev service that the OIDC client extension would start.
 */
final class TestApp {

    /** {@code Authorization} header value of the user {@code alice}. */
    static final String ALICE = "Basic YWxpY2U6YWxpY2U=";

    // The logger of the startup check of the routes bound to the policy
    static final String ROUTES_CHECK_LOGGER = "io.quarkiverse.authzenenforcer.runtime.ProtectedRoutesCheck";

    // The logger of the startup check for the configuration of quarkus-keycloak-authorization
    static final String POLICY_ENFORCER_CHECK_LOGGER = "io.quarkiverse.authzenenforcer.runtime.PolicyEnforcerConfigCheck";

    private TestApp() {
    }

    static QuarkusExtensionTest withPdpAndUsers(QuarkusExtensionTest test) {
        return test
                .overrideConfigKey("quarkus.authzen-enforcer.pdp.url", FakePdp.url())
                .overrideConfigKey("quarkus.keycloak.devservices.enabled", "false")
                .overrideConfigKey("quarkus.http.auth.basic", "true")
                .overrideConfigKey("quarkus.security.users.embedded.enabled", "true")
                .overrideConfigKey("quarkus.security.users.embedded.plain-text", "true")
                .overrideConfigKey("quarkus.security.users.embedded.users.alice", "alice")
                // The tests have Quarkus OpenTelemetry for the tracing tests, which turn it on again
                .overrideConfigKey("quarkus.otel.sdk.disabled", "true");
    }

    /**
     * Configures an OIDC client that obtains its tokens from the fake PDP's token endpoint.
     *
     * @param prefix {@code quarkus.oidc-client} for the default client, {@code quarkus.oidc-client.<name>} for a named
     *        one
     */
    static QuarkusExtensionTest withOidcClient(QuarkusExtensionTest test, String prefix) {
        return test
                .overrideConfigKey(prefix + ".auth-server-url", FakePdp.url())
                .overrideConfigKey(prefix + ".discovery-enabled", "false")
                .overrideConfigKey(prefix + ".token-path", FakePdp.TOKEN_PATH)
                .overrideConfigKey(prefix + ".client-id", "pep")
                // Not a real secret: the fake token endpoint does not check it
                .overrideConfigKey(prefix + ".credentials.secret", UUID.randomUUID().toString());
    }
}
