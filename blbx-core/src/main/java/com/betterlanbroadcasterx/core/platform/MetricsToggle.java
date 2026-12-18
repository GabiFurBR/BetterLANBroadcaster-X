package com.betterlanbroadcasterx.core.platform;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Keeps the bStats session in sync with the {@code metrics-enabled} setting.
 *
 * <p>Metrics are optional: any failure is logged and never affects broadcasting.</p>
 */
public final class MetricsToggle {

    private final Supplier<Runnable> starter;
    private final BlbxLogger logger;
    private Runnable stopAction;

    /**
     * @param starter starts a bStats session and returns the action that stops it
     */
    public MetricsToggle(Supplier<Runnable> starter, BlbxLogger logger) {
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
