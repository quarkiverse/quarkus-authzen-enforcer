package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/bad")
public class BadPolicyNameResource {

    @GET
    @AuthorizationPolicy(name = "authzen:bad.name")
    public String get() {
        return "bad";
    }
}
