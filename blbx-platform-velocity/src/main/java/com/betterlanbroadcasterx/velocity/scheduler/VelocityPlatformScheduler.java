package com.betterlanbroadcasterx.velocity.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Velocity-native implementation of {@link BlbxScheduler}.
 *
 * <p>Isolates serialized multicast UDP I/O and atomic YAML disk persistence onto a dedicated daemon
 * worker ({@link DefaultBlbxScheduler}) so Velocity's Netty/proxy threads are never blocked, while
 * exposing {@link #runProxyAsync(Runnable)} and {@link #scheduleProxyPeriodic(Runnable, Duration, Duration)}
 * backed by Velocity's {@link com.velocitypowered.api.scheduler.Scheduler} with race-free atomic task
 * tracking and idempotent shutdown.</p>
 */
public final class VelocityPlatformScheduler implements BlbxScheduler {

    private final Object plugin;
    private final ProxyServer proxyServer;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler ioWorker;
    private final Set<TrackedVelocityTask> trackedProxyTasks = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTaskHandle> trackedWorkerTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public VelocityPlatformScheduler(Object plugin, ProxyServer proxyServer, BlbxLogger logger) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        if (proxyServer.getScheduler() == null) {
            throw new IllegalStateException("Velocity ProxyServer scheduler is unavailable.");
        }
        this.ioWorker = new DefaultBlbxScheduler("BLBX-Velocity-Worker");
    }

    /**
     * Submits a one-shot non-blocking task onto Velocity's native {@code Scheduler} with race-free
     * lifecycle tracking.
     */
    public void runProxyAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        TrackedVelocityTask slot = registerProxySlot();
        if (slot == null) {
            return;
        }
        try {
            ScheduledTask scheduled = proxyServer.getScheduler()
                    .buildTask(plugin, () -> {
                        try {
                            runSafely("velocity-proxy-async", task);
                        } finally {
                            slot.complete();
                        }
                    })
                    .schedule();
            slot.attach(scheduled);
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    /**
     * Schedules a repeating task on Velocity's native {@code Scheduler} (for lightweight proxy
     * housekeeping such as expired chat session cleanup).
     */
    public ScheduledTaskHandle scheduleProxyPeriodic(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        Objects.requireNonNull(period, "period must not be null");
        if (initialDelay.isNegative() || period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("initialDelay must be >= 0 and period must be > 0.");
        }
        TrackedVelocityTask slot = registerProxySlot();
        if (slot == null) {
            throw new IllegalStateException("VelocityPlatformScheduler is closed.");
        }
        try {
            ScheduledTask scheduled = proxyServer.getScheduler()
                    .buildTask(plugin, () -> runSafely("velocity-proxy-periodic", task))
                    .delay(initialDelay.toMillis(), TimeUnit.MILLISECONDS)
                    .repeat(period.toMillis(), TimeUnit.MILLISECONDS)
                    .schedule();
            slot.attach(scheduled);
            return slot;
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    @Override
    public void runAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            return;
        }
        ioWorker.runAsync(() -> runSafely("velocity-io-worker", task));
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            throw new IllegalStateException("VelocityPlatformScheduler is closed.");
        }
        ScheduledTaskHandle inner = ioWorker.scheduleAtFixedRate(
                () -> runSafely("velocity-broadcast-periodic", task),
                initialDelay,
                period
        );
        TrackedWorkerHandle handle = new TrackedWorkerHandle(inner);
        trackedWorkerTasks.add(handle);
        if (closed.get()) {
            handle.cancel();
        }
        return handle;
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        for (ScheduledTaskHandle handle : trackedWorkerTasks) {
            handle.cancel();
        }
        trackedWorkerTasks.clear();

        for (TrackedVelocityTask slot : trackedProxyTasks) {
            slot.cancel();
        }
        trackedProxyTasks.clear();

        ioWorker.close();
    }

    int trackedProxyTaskCount() {
        return trackedProxyTasks.size();
    }

    private TrackedVelocityTask registerProxySlot() {
        if (closed.get()) {
            return null;
        }
        TrackedVelocityTask slot = new TrackedVelocityTask();
        trackedProxyTasks.add(slot);
        if (closed.get()) {
            trackedProxyTasks.remove(slot);
            return null;
        }
        return slot;
    }

    private void runSafely(String context, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException exception) {
            logger.error("Unhandled exception in Velocity scheduler task (" + context + ").", exception);
        }
    }

    private final class TrackedVelocityTask implements ScheduledTaskHandle {
        private final AtomicReference<ScheduledTask> handleRef = new AtomicReference<>();
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private final AtomicBoolean cancelInvoked = new AtomicBoolean(false);

        void attach(ScheduledTask scheduled) {
            if (scheduled == null) {
                complete();
                return;
            }
            handleRef.set(scheduled);
            if (finished.get()) {
                trackedProxyTasks.remove(this);
                return;
            }
            if (cancelled.get() || closed.get()) {
                cancelHandleOnce(scheduled);
                trackedProxyTasks.remove(this);
                return;
            }
            if (finished.get()) {
                trackedProxyTasks.remove(this);
            }
        }

        void complete() {
            finished.set(true);
            trackedProxyTasks.remove(this);
        }

        @Override
        public void cancel() {
            cancelled.set(true);
            trackedProxyTasks.remove(this);
            ScheduledTask scheduled = handleRef.get();
            if (scheduled != null && !finished.get()) {
                cancelHandleOnce(scheduled);
            }
        }

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }

        private void cancelHandleOnce(ScheduledTask scheduled) {
            if (cancelInvoked.compareAndSet(false, true)) {
                try {
                    scheduled.cancel();
                } catch (RuntimeException exception) {
                    logger.warn("Failed to cancel tracked Velocity task during shutdown.", exception);
                }
            }
        }
    }

    private final class TrackedWorkerHandle implements ScheduledTaskHandle {
        private final ScheduledTaskHandle delegate;

        private TrackedWorkerHandle(ScheduledTaskHandle delegate) {
            this.delegate = delegate;
        }

        @Override
        public void cancel() {
            delegate.cancel();
            trackedWorkerTasks.remove(this);
        }

        @Override
        public boolean isCancelled() {
            return delegate.isCancelled();
        }
    }
}
