package io.quarkiverse.authzenenforcer.it;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/orders")
public class OrderResource {

    // Inferred, POST /orders/{id}/cancel would be refused: the policy authzen:cancel names its request
    @POST
    @Path("/{id}/cancel")
    @AuthorizationPolicy(name = "authzen:cancel")
    public String cancel(@PathParam("id") String id) {
        return "cancel " + id;
    }
}
