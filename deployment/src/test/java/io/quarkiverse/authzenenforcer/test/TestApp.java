package io.quarkiverse.authzenenforcer.test;

import io.quarkus.test.QuarkusExtensionTest;

/** The configuration that the tests share: the fake PDP and the users of basic authentication. */
final class TestApp {

    /** {@code Authorization} header value of the user {@code alice}. */
    static final String ALICE = "Basic YWxpY2U6YWxpY2U=";

    private TestApp() {
    }

    static QuarkusExtensionTest withPdpAndUsers(QuarkusExtensionTest test) {
        return test
                .overrideConfigKey("quarkus.authzen-enforcer.pdp-url", FakePdp.url())
                .overrideConfigKey("quarkus.http.auth.basic", "true")
                .overrideConfigKey("quarkus.security.users.embedded.enabled", "true")
                .overrideConfigKey("quarkus.security.users.embedded.plain-text", "true")
                .overrideConfigKey("quarkus.security.users.embedded.users.alice", "alice");
    }
}
