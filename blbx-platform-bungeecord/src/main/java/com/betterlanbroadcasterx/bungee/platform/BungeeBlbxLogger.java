package com.betterlanbroadcasterx.bungee.platform;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bridges {@link BlbxLogger} to BungeeCord/Waterfall's {@link java.util.logging.Logger}.
 */
public final class BungeeBlbxLogger implements BlbxLogger {

    private final Logger delegate;

    public BungeeBlbxLogger(Logger delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
    }

    @Override
    public void info(String message) {
        delegate.info(message);
    }

    @Override
    public void warn(String message) {
        delegate.warning(message);
    }

    @Override
    public void warn(String message, Throwable cause) {
        delegate.log(Level.WARNING, message, cause);
    }

    @Override
    public void error(String message) {
        delegate.severe(message);
    }

    @Override
    public void error(String message, Throwable cause) {
        delegate.log(Level.SEVERE, message, cause);
    }

    @Override
    public void debug(String message) {
        delegate.fine(message);
    }
}
