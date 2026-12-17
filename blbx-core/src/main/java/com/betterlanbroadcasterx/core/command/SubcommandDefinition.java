package com.betterlanbroadcasterx.core.command;

import java.util.Objects;

/**
 * Metadata descriptor for a registered BLBX subcommand.
 */
public record SubcommandDefinition(
        String name,
        String permission,
        String usageSuffix,
        String descriptionKey
) {

    public SubcommandDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be null or blank.");
        }
        Objects.requireNonNull(permission, "permission must not be null");
        usageSuffix = usageSuffix == null ? name : usageSuffix;
        Objects.requireNonNull(descriptionKey, "descriptionKey must not be null");
    }

    /** Whether the usage shows something after the name, such as {@code setport <port|auto>}. */
    public boolean acceptsArguments() {
        return !usageSuffix.equals(name);
    }
}
