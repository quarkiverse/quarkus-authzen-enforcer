package io.quarkiverse.authzenenforcer.test;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import io.quarkus.security.PermissionChecker;
import io.quarkus.security.PermissionsAllowed;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;

@Path("/permissions")
public class PermissionResource {

    @GET
    @Path("/read")
    @PermissionsAllowed("handbook:read")
    public String read() {
        return "read";
    }

    @GET
    @Path("/reactive")
    @PermissionsAllowed("handbook:read")
    public Uni<String> reactive() {
        return Uni.createFrom().item("reactive");
    }

    // Quarkus Security merges the actions of permissions with the same name into one permission
    @GET
    @Path("/edit")
    @PermissionsAllowed({ "handbook:update", "handbook:read" })
    public String edit() {
        return "edit";
    }

    @GET
    @Path("/forbidden")
    @PermissionsAllowed({ "handbook:read", "handbook:forbidden" })
    public String forbidden() {
        return "forbidden";
    }

    @GET
    @Path("/denied")
    @PermissionsAllowed("denied:read")
    public String denied() {
        return "denied";
    }

    @GET
    @Path("/unavailable")
    @PermissionsAllowed("unavailable:read")
    public String unavailable() {
        return "unavailable";
    }

    @GET
    @Path("/unavailable-reactive")
    @PermissionsAllowed("unavailable:read")
    public Uni<String> unavailableReactive() {
        return Uni.createFrom().item("unavailable");
    }

    @GET
    @Path("/without-action")
    @PermissionsAllowed("handbook")
    public String withoutAction() {
        return "without action";
    }

    @GET
    @Path("/archive")
    @PermissionsAllowed("archive")
    public String archive() {
        return "archive";
    }

    @GET
    @Path("/purge")
    @PermissionsAllowed("purge")
    public String purge() {
        return "purge";
    }

    @GET
    @Path("/documents/{id}")
    @PermissionsAllowed(value = "document:read", permission = DocumentPermission.class, params = "id")
    public String document(@PathParam("id") String id) {
        return "document " + id;
    }

    // The application decides these permissions itself
    @PermissionChecker("archive")
    boolean canArchive(SecurityIdentity identity) {
        return true;
    }

    @PermissionChecker("purge")
    boolean canPurge(SecurityIdentity identity) {
        return false;
    }
}
