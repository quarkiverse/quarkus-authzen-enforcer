package io.quarkiverse.authzenenforcer.test;

import java.security.Permission;
import java.util.Arrays;
import java.util.Objects;

/** A permission of the application whose name is the id of a document, taken from a parameter of the method. */
public class DocumentPermission extends Permission {

    private final String actions;

    public DocumentPermission(String name, String[] actions, String id) {
        super(id);
        this.actions = String.join(",", actions);
    }

    @Override
    public boolean implies(Permission permission) {
        return false;
    }

    @Override
    public String getActions() {
        return actions;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof DocumentPermission that && Objects.equals(getName(), that.getName())
                && actions.equals(that.actions);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(new Object[] { getName(), actions });
    }
}
