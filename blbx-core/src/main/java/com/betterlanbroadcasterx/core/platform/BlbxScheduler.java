package com.betterlanbroadcasterx.core.platform;

import java.time.Duration;

/**
 * Platform-independent asynchronous execution and periodic scheduling contract.
 *
 * <p>Allows {@code blbx-core} to schedule non-blocking I/O, persistence, and periodic broadcasts
 * without referencing {@code BukkitScheduler}, Folia's {@code AsyncScheduler}, Velocity's
 * {@code Scheduler}, or BungeeCord's {@code TaskScheduler}.</p>
 */
public interface BlbxScheduler extends AutoCloseable {

    /**
     * Submits a one-shot task to run asynchronously off any server/region main thread.
     */
    void runAsync(Runnable task);

    /**
     * Schedules a periodic task to execute asynchronously off any server/region main thread.
     */
    ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period);

    /**
     * Releases any executor resources owned by this scheduler.
     */
    @Override
    void close();
}
