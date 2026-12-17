package io.quarkiverse.authzenenforcer.it;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/documents")
@AuthorizationPolicy(name = "authzen")
public class AuthzenEnforcerResource {

    @GET
    @Path("/{id}")
    public String read(@PathParam("id") String id) {
        return "read " + id;
    }
}
