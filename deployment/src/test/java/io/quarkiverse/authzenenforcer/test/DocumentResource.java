package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/documents")
@AuthorizationPolicy(name = "authzen")
public class DocumentResource {

    @GET
    public String list() {
        return "list";
    }

    @GET
    @Path("/{id}")
    public String read(@PathParam("id") String id) {
        return "read " + id;
    }

    @DELETE
    @Path("{id}")
    public String delete(@PathParam("id") String id) {
        return "delete " + id;
    }

    @POST
    @Path("/{id}/cancel")
    public String cancel(@PathParam("id") String id) {
        return "cancel " + id;
    }
}
