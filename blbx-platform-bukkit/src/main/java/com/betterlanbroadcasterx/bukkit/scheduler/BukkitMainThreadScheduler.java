package com.betterlanbroadcasterx.bukkit.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Standard Bukkit/Spigot/Paper/Purpur implementation of {@link BukkitPlatformScheduler}.
 *
 * <p>Routes Bukkit UI/server operations to the server main thread via {@code BukkitScheduler} using
 * race-free atomic task tracking while isolating UDP multicast I/O and YAML persistence onto a
 * dedicated single-threaded daemon worker.</p>
 */
public final class BukkitMainThreadScheduler implements BukkitPlatformScheduler {

    private final Plugin plugin;
    private final Server server;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler ioWorker;
    private final Set<TrackedSyncTask> trackedSyncTasks = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTaskHandle> trackedWorkerTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public BukkitMainThreadScheduler(Plugin plugin, Server server, BlbxLogger logger) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        if (server.getScheduler() == null) {
            throw new IllegalStateException("BukkitScheduler is unavailable.");
        }
        this.ioWorker = new DefaultBlbxScheduler("BLBX-Bukkit-Worker");
    }

    @Override
    public boolean isFolia() {
        return false;
    }

    @Override
    public void runGlobal(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get() || !plugin.isEnabled()) {
            return;
        }
        if (server.isPrimaryThread()) {
            runSafely("bukkit-main", task);
            return;
        }
        TrackedSyncTask slot = new TrackedSyncTask();
        trackedSyncTasks.add(slot);
        if (closed.get()) {
            trackedSyncTasks.remove(slot);
            return;
        }
        try {
            BukkitTask bukkitTask = server.getScheduler().runTask(plugin, () -> {
                try {
                    runSafely("bukkit-main", task);
                } finally {
                    slot.complete();
                }
            });
            slot.attach(bukkitTask);
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    @Override
    public void runForPlayer(Player player, Runnable task) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(task, "task must not be null");
        runGlobal(() -> {
            if (player.isOnline()) {
                task.run();
            }
        });
    }

    @Override
    public void runAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            return;
        }
        ioWorker.runAsync(() -> runSafely("bukkit-async", task));
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            throw new IllegalStateException("BukkitMainThreadScheduler is closed.");
        }
        ScheduledTaskHandle inner = ioWorker.scheduleAtFixedRate(
                () -> runSafely("bukkit-periodic", task),
                initialDelay,
                period
        );
        TrackedHandle handle = new TrackedHandle(inner);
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

        for (TrackedSyncTask syncTask : trackedSyncTasks) {
            syncTask.cancel();
        }
        trackedSyncTasks.clear();

        ioWorker.close();
    }

    int trackedSyncTaskCount() {
        return trackedSyncTasks.size();
    }

    private void runSafely(String context, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException exception) {
            logger.error("Unhandled exception in Bukkit scheduler task (" + context + ").", exception);
        }
    }

    private final class TrackedSyncTask {
        private final AtomicReference<BukkitTask> handleRef = new AtomicReference<>();
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private final AtomicBoolean cancelInvoked = new AtomicBoolean(false);

        void attach(BukkitTask bukkitTask) {
            if (bukkitTask == null) {
                complete();
                return;
            }
            handleRef.set(bukkitTask);
            if (finished.get()) {
                trackedSyncTasks.remove(this);
                return;
            }
            if (cancelled.get() || closed.get()) {
                cancelOnce(bukkitTask);
                trackedSyncTasks.remove(this);
                return;
            }
            if (finished.get()) {
                trackedSyncTasks.remove(this);
            }
        }

        void complete() {
            finished.set(true);
            trackedSyncTasks.remove(this);
        }

        void cancel() {
            cancelled.set(true);
            trackedSyncTasks.remove(this);
            BukkitTask bukkitTask = handleRef.get();
            if (bukkitTask != null && !finished.get()) {
                cancelOnce(bukkitTask);
            }
        }

        private void cancelOnce(BukkitTask bukkitTask) {
            if (cancelInvoked.compareAndSet(false, true)) {
                try {
                    bukkitTask.cancel();
                } catch (RuntimeException exception) {
                    logger.warn("Failed to cancel tracked Bukkit sync task during shutdown.", exception);
                }
            }
        }
    }

    private final class TrackedHandle implements ScheduledTaskHandle {
        private final ScheduledTaskHandle delegate;

        private TrackedHandle(ScheduledTaskHandle delegate) {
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
