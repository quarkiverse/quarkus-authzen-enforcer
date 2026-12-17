package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;
import io.smallrye.common.annotation.NonBlocking;

@Path("/reports")
@AuthorizationPolicy(name = "authzen")
public class ReportResource {

    @GET
    @Path("/{id: [0-9]+}")
    public String read(@PathParam("id") String id) {
        return "report " + id;
    }

    @DELETE
    @Path("/{id}")
    @NonBlocking
    public String delete(@PathParam("id") String id) {
        return "delete " + id;
    }
}
