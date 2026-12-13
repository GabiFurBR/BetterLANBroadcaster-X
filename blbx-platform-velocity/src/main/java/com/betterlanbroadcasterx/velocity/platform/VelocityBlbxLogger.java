package com.betterlanbroadcasterx.velocity.platform;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.slf4j.Logger;

import java.util.Objects;

/**
 * Bridges {@link BlbxLogger} to Velocity's injected SLF4J {@link Logger}.
 */
public final class VelocityBlbxLogger implements BlbxLogger {

    private final Logger delegate;

    public VelocityBlbxLogger(Logger delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
    }

    @Override
    public void info(String message) {
        delegate.info("{}", message);
    }

    @Override
    public void warn(String message) {
        delegate.warn("{}", message);
    }

    @Override
    public void warn(String message, Throwable cause) {
        delegate.warn("{}", message, cause);
    }

    @Override
    public void error(String message) {
        delegate.error("{}", message);
    }

    @Override
    public void error(String message, Throwable cause) {
        delegate.error("{}", message, cause);
    }

    @Override
    public void debug(String message) {
        delegate.debug("{}", message);
    }
}
