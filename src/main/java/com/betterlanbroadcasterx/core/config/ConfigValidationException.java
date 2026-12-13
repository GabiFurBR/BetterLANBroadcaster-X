package com.betterlanbroadcasterx.core.config;

/**
 * Thrown when a {@link BroadcastConfig} value violates validation rules.
 */
public final class ConfigValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ConfigValidationException(String message) {
        super(message);
    }

    public ConfigValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
