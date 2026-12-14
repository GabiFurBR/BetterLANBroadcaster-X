package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Isolated Folia scheduler implementation using {@link GlobalRegionScheduler}, {@link EntityScheduler},
 * and {@link AsyncScheduler} — never invoking {@code Server.getScheduler()} ({@code BukkitScheduler}).
 *
 * <p><strong>Status:</strong> Experimental — initial homologation verified on Folia 1.21.11;
 * not yet certified for high-concurrency multi-region production soak workloads.</p>
 */
public final class FoliaRegionScheduler implements BukkitPlatformScheduler {

    private final Plugin plugin;
    private final GlobalRegionScheduler globalRegionScheduler;
    private final AsyncScheduler asyncScheduler;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler networkWorker;
    private final Set<TrackedFoliaTask> trackedFoliaTasks = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTaskHandle> trackedWorkerTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public FoliaRegionScheduler(Plugin plugin, Server server, BlbxLogger logger) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        Objects.requireNonNull(server, "server must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");

        GlobalRegionScheduler global = server.getGlobalRegionScheduler();
        AsyncScheduler async = server.getAsyncScheduler();
        if (global == null || async == null) {
            throw new IllegalStateException(
                    "Folia regionized schedulers are unavailable; refusing unsafe fallback to BukkitScheduler."
            );
        }

        this.globalRegionScheduler = global;
        this.asyncScheduler = async;
        this.networkWorker = new DefaultBlbxScheduler("BLBX-Folia-Worker");
    }

    @Override
    public boolean isFolia() {
        return true;
    }

    @Override
    public void runGlobal(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        TrackedFoliaTask slot = registerTaskSlot();
        if (slot == null) {
            return;
        }
        try {
            ScheduledTask scheduled = globalRegionScheduler.run(plugin, ignored -> {
                try {
                    runSafely("folia-global", task);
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

    @Override
    public void runForPlayer(Player player, Runnable task) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get() || !plugin.isEnabled()) {
            return;
        }
        EntityScheduler entityScheduler = player.getScheduler();
        if (entityScheduler == null) {
            logger.warn("Player EntityScheduler unavailable for '" + player.getName()
                    + "'; aborting player UI action safely instead of running on wrong thread.");
            return;
        }
        TrackedFoliaTask slot = registerTaskSlot();
        if (slot == null) {
            return;
        }
        try {
            ScheduledTask scheduled = entityScheduler.run(
                    plugin,
                    ignored -> {
                        try {
                            if (player.isOnline()) {
                                runSafely("folia-entity", task);
                            }
                        } finally {
                            slot.complete();
                        }
                    },
                    () -> {
                        slot.complete();
                        logger.debug("Skipped Folia entity task because player retired before execution: " + player.getName());
                    }
            );
            slot.attach(scheduled);
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    public void runFoliaAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        TrackedFoliaTask slot = registerTaskSlot();
        if (slot == null) {
            return;
        }
        try {
            ScheduledTask scheduled = asyncScheduler.runNow(plugin, ignored -> {
                try {
                    runSafely("folia-async", task);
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

    @Override
    public void runAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            return;
        }
        networkWorker.runAsync(() -> runSafely("folia-worker", task));
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            throw new IllegalStateException("FoliaRegionScheduler is closed.");
        }
        ScheduledTaskHandle inner = networkWorker.scheduleAtFixedRate(
                () -> runSafely("folia-periodic", task),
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

        for (TrackedFoliaTask slot : trackedFoliaTasks) {
            slot.cancel();
        }
        trackedFoliaTasks.clear();

        try {
            asyncScheduler.cancelTasks(plugin);
            globalRegionScheduler.cancelTasks(plugin);
        } catch (RuntimeException exception) {
            logger.warn("Error cancelling Folia plugin tasks during shutdown.", exception);
        }

        networkWorker.close();
    }

    public int trackedFoliaTaskCount() {
        return trackedFoliaTasks.size();
    }

    private TrackedFoliaTask registerTaskSlot() {
        if (closed.get() || !plugin.isEnabled()) {
            return null;
        }
        TrackedFoliaTask slot = new TrackedFoliaTask();
        trackedFoliaTasks.add(slot);
        if (closed.get()) {
            trackedFoliaTasks.remove(slot);
            return null;
        }
        return slot;
    }

    private void runSafely(String context, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException exception) {
            logger.error("Unhandled exception in Folia scheduler task (" + context + ").", exception);
        }
    }

    private final class TrackedFoliaTask {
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
                trackedFoliaTasks.remove(this);
                return;
            }
            if (cancelled.get() || closed.get()) {
                cancelHandleOnce(scheduled);
                trackedFoliaTasks.remove(this);
                return;
            }
            if (finished.get()) {
                trackedFoliaTasks.remove(this);
            }
        }

        void complete() {
            finished.set(true);
            trackedFoliaTasks.remove(this);
        }

        void cancel() {
            cancelled.set(true);
            trackedFoliaTasks.remove(this);
            ScheduledTask scheduled = handleRef.get();
            if (scheduled != null && !finished.get()) {
                cancelHandleOnce(scheduled);
            }
        }

        private void cancelHandleOnce(ScheduledTask scheduled) {
            if (cancelInvoked.compareAndSet(false, true)) {
                try {
                    scheduled.cancel();
                } catch (RuntimeException exception) {
                    logger.warn("Failed to cancel tracked Folia task during shutdown.", exception);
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
