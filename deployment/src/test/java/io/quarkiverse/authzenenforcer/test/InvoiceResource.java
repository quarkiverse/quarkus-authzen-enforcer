package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

// A route that cannot be inferred: the variable {tenant} follows no static segment
@Path("/{tenant}/invoices")
@AuthorizationPolicy(name = "authzen:invoices")
public class InvoiceResource {

    @GET
    public String list(@PathParam("tenant") String tenant) {
        return "list " + tenant;
    }

    @GET
    @Path("/{id}")
    @AuthorizationPolicy(name = "authzen:invoice")
    public String read(@PathParam("tenant") String tenant, @PathParam("id") String id) {
        return "read " + id;
    }
}
