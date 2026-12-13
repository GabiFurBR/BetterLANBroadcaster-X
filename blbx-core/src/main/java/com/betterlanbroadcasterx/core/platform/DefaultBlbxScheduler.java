package com.betterlanbroadcasterx.core.platform;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Default single-threaded daemon {@link BlbxScheduler} for serializing network lifecycle and
 * periodic LAN multicast broadcasts off Minecraft server/region threads.
 */
public final class DefaultBlbxScheduler implements BlbxScheduler {

    private static final long SHUTDOWN_TIMEOUT_SECONDS = 2L;
    private static final long IDLE_KEEP_ALIVE_SECONDS = 60L;

    private final ScheduledThreadPoolExecutor executor;

    public DefaultBlbxScheduler() {
        this("BLBX-Broadcaster");
    }

    public DefaultBlbxScheduler(String threadName) {
        if (threadName == null || threadName.isBlank()) {
            throw new IllegalArgumentException("threadName must not be null or blank.");
        }
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, threadName);
            thread.setDaemon(true);
            return thread;
        };
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(1, threadFactory);
        pool.setRemoveOnCancelPolicy(true);
        pool.setKeepAliveTime(IDLE_KEEP_ALIVE_SECONDS, TimeUnit.SECONDS);
        pool.allowCoreThreadTimeOut(true);
        this.executor = pool;
    }

    @Override
    public void runAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        executor.execute(task);
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        Objects.requireNonNull(period, "period must not be null");
        if (initialDelay.isNegative()) {
            throw new IllegalArgumentException("initialDelay must not be negative.");
        }
        if (period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("period must be strictly positive.");
        }

        ScheduledFuture<?> future = executor.scheduleAtFixedRate(
                task,
                initialDelay.toMillis(),
                period.toMillis(),
                TimeUnit.MILLISECONDS
        );
        return new FutureTaskHandle(future);
    }

    @Override
    public void close() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private record FutureTaskHandle(ScheduledFuture<?> future) implements ScheduledTaskHandle {
        @Override
        public void cancel() {
            future.cancel(false);
        }

        @Override
        public boolean isCancelled() {
            return future.isCancelled();
        }
    }
}
