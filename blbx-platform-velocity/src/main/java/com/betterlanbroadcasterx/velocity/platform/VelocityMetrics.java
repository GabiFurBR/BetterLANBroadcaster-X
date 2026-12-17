package com.betterlanbroadcasterx.velocity.platform;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Keeps the bStats session in sync with the {@code metrics-enabled} setting.
 *
 * <p>Metrics are optional: any failure is logged and never affects broadcasting.</p>
 */
public final class VelocityMetrics {

    /** bStats service "BetterLANBroadcaster Velocity", in use since 1.1.1. */
    public static final int BSTATS_PLUGIN_ID = 34465;

    private final Supplier<Runnable> starter;
    private final BlbxLogger logger;
    private Runnable stopAction;

    /**
     * @param starter starts a bStats session and returns the action that stops it
     */
    public VelocityMetrics(Supplier<Runnable> starter, BlbxLogger logger) {
        this.starter = Objects.requireNonNull(starter, "starter must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    public synchronized void setEnabled(boolean enabled) {
        if (enabled == (stopAction != null)) {
            return;
        }
        try {
            if (enabled) {
                stopAction = starter.get();
            } else {
                Runnable stop = stopAction;
                stopAction = null;
                stop.run();
            }
        } catch (RuntimeException exception) {
            logger.warn("Could not update bStats metrics. Broadcasting is not affected.", exception);
        }
    }
}
