package io.quarkiverse.authzenenforcer.it;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import io.quarkus.security.PermissionsAllowed;

/**
 * Permission checks of Quarkus Security, answered by the PDP when {@code quarkus.authzen-enforcer.permissions.enabled}
 * is set: the name of a permission is the resource id, and every action of the same name must be permitted.
 */
@Path("/permissions")
public class PermissionResource {

    @GET
    @Path("/read")
    @PermissionsAllowed("doc-1:read")
    public String read() {
        return "read";
    }

    @GET
    @Path("/read-and-update")
    @PermissionsAllowed({ "doc-1:read", "doc-1:update" })
    public String readAndUpdate() {
        return "read and update";
    }

    @GET
    @Path("/read-and-delete")
    @PermissionsAllowed({ "doc-1:read", "doc-1:delete" })
    public String readAndDelete() {
        return "read and delete";
    }
}
