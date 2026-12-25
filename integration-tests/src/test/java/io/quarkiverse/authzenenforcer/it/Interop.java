package io.quarkiverse.authzenenforcer.it;

import static io.restassured.RestAssured.given;

import java.util.HashMap;
import java.util.Map;

import io.restassured.specification.RequestSpecification;

/** What the interop tests share: the configuration that both PDPs need, and the callers. */
final class Interop {

    private Interop() {
    }

    /** The configuration of a PDP, with the resource type and the permission checks that the policies of both use. */
    static Map<String, String> config(Map<String, String> pdp) {
        Map<String, String> config = new HashMap<>(pdp);
        // The policies name the resource type document; the routes are under /documents
        config.put("quarkus.authzen-enforcer.resource.type-names.documents", "document");
        config.put("quarkus.authzen-enforcer.permissions.enabled", "true");
        config.put("quarkus.authzen-enforcer.permissions.resource-type", "document");
        return config;
    }

    /** A request of a user of application.properties, whose password is the user name. */
    static RequestSpecification as(String user) {
        return given().auth().preemptive().basic(user, user);
    }
}
