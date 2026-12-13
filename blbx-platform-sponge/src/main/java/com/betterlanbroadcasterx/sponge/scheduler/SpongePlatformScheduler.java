package com.betterlanbroadcasterx.sponge.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import org.spongepowered.api.scheduler.ScheduledTask;
import org.spongepowered.api.scheduler.Scheduler;
import org.spongepowered.api.scheduler.Task;
import org.spongepowered.plugin.PluginContainer;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * SpongeAPI 10 implementation of {@link BlbxScheduler}.
 *
 * <p>Combines race-free atomic task tracking over Sponge's async {@link Scheduler} with a dedicated
 * single-threaded daemon worker ({@link DefaultBlbxScheduler}) for serialized UDP multicast and YAML
 * persistence off the server tick thread.</p>
 */
public final class SpongePlatformScheduler implements BlbxScheduler {

    private final PluginContainer pluginContainer;
    private final Scheduler spongeAsyncScheduler;
    private final Supplier<Task.Builder> taskBuilderSupplier;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler ioWorker;
    private final Set<TrackedSpongeTask> trackedSpongeTasks = ConcurrentHashMap.newKeySet();
    private final Set<ScheduledTaskHandle> trackedWorkerTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public SpongePlatformScheduler(
            PluginContainer pluginContainer,
            Scheduler spongeAsyncScheduler,
            BlbxLogger logger
    ) {
        this(pluginContainer, spongeAsyncScheduler, Task::builder, logger);
    }

    public SpongePlatformScheduler(
            PluginContainer pluginContainer,
            Scheduler spongeAsyncScheduler,
            Supplier<Task.Builder> taskBuilderSupplier,
            BlbxLogger logger
    ) {
        this.pluginContainer = Objects.requireNonNull(pluginContainer, "pluginContainer must not be null");
        this.spongeAsyncScheduler = Objects.requireNonNull(spongeAsyncScheduler, "spongeAsyncScheduler must not be null");
        this.taskBuilderSupplier = Objects.requireNonNull(taskBuilderSupplier, "taskBuilderSupplier must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.ioWorker = new DefaultBlbxScheduler("BLBX-Sponge-Worker");
    }

    public void runSpongeAsync(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        TrackedSpongeTask slot = registerSpongeSlot();
        if (slot == null) {
            return;
        }
        try {
            Task built = taskBuilderSupplier.get()
                    .plugin(pluginContainer)
                    .execute(() -> {
                        try {
                            runSafely("sponge-async", task);
                        } finally {
                            slot.complete();
                        }
                    })
                    .build();
            ScheduledTask scheduled = spongeAsyncScheduler.submit(built);
            slot.attach(scheduled);
        } catch (RuntimeException exception) {
            slot.complete();
            throw exception;
        }
    }

    public ScheduledTaskHandle scheduleSpongePeriodic(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        Objects.requireNonNull(period, "period must not be null");
        if (initialDelay.isNegative() || period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("initialDelay must be >= 0 and period must be > 0.");
        }
        TrackedSpongeTask slot = registerSpongeSlot();
        if (slot == null) {
            throw new IllegalStateException("SpongePlatformScheduler is closed.");
        }
        try {
            Task built = taskBuilderSupplier.get()
                    .plugin(pluginContainer)
                    .delay(initialDelay)
                    .interval(period)
                    .execute(() -> runSafely("sponge-periodic", task))
                    .build();
            ScheduledTask scheduled = spongeAsyncScheduler.submit(built);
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
        ioWorker.runAsync(() -> runSafely("sponge-io-worker", task));
    }

    @Override
    public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        Objects.requireNonNull(task, "task must not be null");
        if (closed.get()) {
            throw new IllegalStateException("SpongePlatformScheduler is closed.");
        }
        ScheduledTaskHandle inner = ioWorker.scheduleAtFixedRate(
                () -> runSafely("sponge-broadcast-periodic", task),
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

        for (TrackedSpongeTask slot : trackedSpongeTasks) {
            slot.cancel();
        }
        trackedSpongeTasks.clear();

        ioWorker.close();
    }

    int trackedSpongeTaskCount() {
        return trackedSpongeTasks.size();
    }

    private TrackedSpongeTask registerSpongeSlot() {
        if (closed.get()) {
            return null;
        }
        TrackedSpongeTask slot = new TrackedSpongeTask();
        trackedSpongeTasks.add(slot);
        if (closed.get()) {
            trackedSpongeTasks.remove(slot);
            return null;
        }
        return slot;
    }

    private void runSafely(String context, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException exception) {
            logger.error("Unhandled exception in Sponge scheduler task (" + context + ").", exception);
        }
    }

    private final class TrackedSpongeTask implements ScheduledTaskHandle {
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
                trackedSpongeTasks.remove(this);
                return;
            }
            if (cancelled.get() || closed.get()) {
                cancelOnce(scheduled);
                trackedSpongeTasks.remove(this);
                return;
            }
            if (finished.get()) {
                trackedSpongeTasks.remove(this);
            }
        }

        void complete() {
            finished.set(true);
            trackedSpongeTasks.remove(this);
        }

        @Override
        public void cancel() {
            cancelled.set(true);
            trackedSpongeTasks.remove(this);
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
                    logger.warn("Failed to cancel tracked Sponge task during shutdown.", exception);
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
