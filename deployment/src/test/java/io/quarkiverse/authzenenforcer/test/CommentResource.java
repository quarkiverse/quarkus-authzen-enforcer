package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

/** A template that repeats a variable name: Quarkus REST accepts it and keeps one value for the name. */
@Path("/docs/{id}/comments")
@AuthorizationPolicy(name = "authzen")
public class CommentResource {

    @GET
    @Path("/{id}")
    public String read(@PathParam("id") String id) {
        return "read " + id;
    }
}
