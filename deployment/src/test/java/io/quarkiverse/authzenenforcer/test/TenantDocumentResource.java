package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/tenants/{tenant}/documents")
public class TenantDocumentResource {

    @GET
    @AuthorizationPolicy(name = "authzen")
    public String list(@PathParam("tenant") String tenant) {
        return "list " + tenant;
    }
}
