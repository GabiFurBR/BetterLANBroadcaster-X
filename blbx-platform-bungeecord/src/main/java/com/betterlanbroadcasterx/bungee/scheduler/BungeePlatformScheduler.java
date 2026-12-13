package com.betterlanbroadcasterx.bungee.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.scheduler.ScheduledTask;
import net.md_5.bungee.api.scheduler.TaskScheduler;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * BungeeCord/Waterfall implementation of {@link BlbxScheduler}.
 *
 * <p>Combines race-free atomic task tracking over BungeeCord's {@link TaskScheduler} with a dedicated
 * single-threaded daemon worker ({@link DefaultBlbxScheduler}) for UDP multicast and YAML disk I/O.</p>
 */
public final class BungeePlatformScheduler implements BlbxScheduler {

    private final Plugin plugin;
    private final TaskScheduler proxyScheduler;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler ioWorker;
    private final Set<TrackedBungeeTask> trackedProxyTasks = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTaskHandle> trackedWorkerTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public BungeePlatformScheduler(Plugin plugin, ProxyServer proxyServer, BlbxLogger logger) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        Objects.requireNonNull(proxyServer, "proxyServer must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        TaskScheduler scheduler = proxyServer.getScheduler();
        if (scheduler == null) {
            throw new IllegalStateException("BungeeCord TaskScheduler is unavailable.");
        }
        this.proxyScheduler = scheduler;
        this.ioWorker = new DefaultBlbxScheduler("BLBX-Bungee-Worker");
    }

    public void runProxyAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        TrackedBungeeTask slot = registerProxySlot();
        if (slot == null) {
            return;
        }
        try {
            ScheduledTask scheduled = proxyScheduler.runAsync(plugin, () -> {
                try {
                    runSafely("bungee-proxy-async", task);
                } finally {
                    slot.complete();
                }
            });
            slot.attach(scheduled);
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    public ScheduledTaskHandle scheduleProxyPeriodic(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        Objects.requireNonNull(period, "period must not be null");
        if (initialDelay.isNegative() || period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("initialDelay must be >= 0 and period must be > 0.");
        }
        TrackedBungeeTask slot = registerProxySlot();
        if (slot == null) {
            throw new IllegalStateException("BungeePlatformScheduler is closed.");
        }
        try {
            ScheduledTask scheduled = proxyScheduler.schedule(
                    plugin,
                    () -> runSafely("bungee-proxy-periodic", task),
                    initialDelay.toMillis(),
                    period.toMillis(),
                    TimeUnit.MILLISECONDS
            );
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
        ioWorker.runAsync(() -> runSafely("bungee-io-worker", task));
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            throw new IllegalStateException("BungeePlatformScheduler is closed.");
        }
        ScheduledTaskHandle inner = ioWorker.scheduleAtFixedRate(
                () -> runSafely("bungee-broadcast-periodic", task),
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

        for (TrackedBungeeTask slot : trackedProxyTasks) {
            slot.cancel();
        }
        trackedProxyTasks.clear();

        try {
            proxyScheduler.cancel(plugin);
        } catch (RuntimeException exception) {
            logger.warn("Error cancelling BungeeCord plugin tasks during shutdown.", exception);
        }

        ioWorker.close();
    }

    int trackedProxyTaskCount() {
        return trackedProxyTasks.size();
    }

    private TrackedBungeeTask registerProxySlot() {
        if (closed.get()) {
            return null;
        }
        TrackedBungeeTask slot = new TrackedBungeeTask();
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
            logger.error("Unhandled exception in BungeeCord scheduler task (" + context + ").", exception);
        }
    }

    private final class TrackedBungeeTask implements ScheduledTaskHandle {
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
                cancelOnce(scheduled);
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
                cancelOnce(scheduled);
            }
        }

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }

        private void cancelOnce(ScheduledTask scheduled) {
            if (cancelInvoked.compareAndSet(false, true)) {
                try {
                    scheduled.cancel();
                } catch (RuntimeException exception) {
                    logger.warn("Failed to cancel tracked BungeeCord task during shutdown.", exception);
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
