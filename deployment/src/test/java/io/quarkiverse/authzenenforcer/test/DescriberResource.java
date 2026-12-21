package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.OPTIONS;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.vertx.http.security.AuthorizationPolicy;

@Path("/describers")
@AuthorizationPolicy(name = "authzen")
public class DescriberResource {

    /** Calls of {@link #describe(String)}; a system property, as the class is loaded twice. */
    static final String CALLS = DescriberResource.class.getName() + ".calls";

    @OPTIONS
    @Path("/{id}")
    public String describe(@PathParam("id") String id) {
        System.setProperty(CALLS, String.valueOf(Integer.getInteger(CALLS, 0) + 1));
        return "describe " + id;
    }

    @GET
    @Path("/{id}")
    public String read(@PathParam("id") String id) {
        return "read " + id;
    }
}
