package com.betterlanbroadcasterx.core.command;

import java.util.List;
import java.util.Objects;

/**
 * Structured outcome of executing a command through {@link BlbxCommandRouter}.
 */
public record CommandExecutionResult(
        Status status,
        String messageKey,
        List<String> renderedMessages
) {

    public enum Status {
        SUCCESS,
        PERMISSION_DENIED,
        INVALID_USAGE,
        UNSUPPORTED,
        FAILURE
    }

    public CommandExecutionResult {
        Objects.requireNonNull(status, "status must not be null");
        renderedMessages = renderedMessages == null ? List.of() : List.copyOf(renderedMessages);
    }

    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }
}
