package com.betterlanbroadcasterx.core.platform;

/**
 * Handle for cancelling a scheduled asynchronous or periodic task created through {@link BlbxScheduler}.
 */
public interface ScheduledTaskHandle {

    void cancel();

    boolean isCancelled();
}
