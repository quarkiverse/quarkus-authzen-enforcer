package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/orders")
public class OrderResource {

    @POST
    @Path("/{id}/cancel")
    @AuthorizationPolicy(name = "authzen:cancel")
    public String cancel(@PathParam("id") String id) {
        return "cancel " + id;
    }

    @GET
    @Path("/{id}")
    @AuthorizationPolicy(name = "authzen")
    public String read(@PathParam("id") String id) {
        return "read " + id;
    }
}
