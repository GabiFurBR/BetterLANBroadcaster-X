package com.betterlanbroadcasterx.core.command;

import java.util.List;
import java.util.Objects;

/**
 * Immutable command invocation context passed to {@link BlbxCommandRouter}.
 */
public record CommandContext(CommandSender sender, String rootLabel, List<String> arguments) {

    public CommandContext {
        Objects.requireNonNull(sender, "sender must not be null");
        rootLabel = (rootLabel == null || rootLabel.isBlank()) ? "blb" : rootLabel.trim();
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
    }

    public static CommandContext of(CommandSender sender, String rootLabel, String... args) {
        return new CommandContext(sender, rootLabel, args == null ? List.of() : List.of(args));
    }
}
