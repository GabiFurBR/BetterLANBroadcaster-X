package com.betterlanbroadcasterx.paper.scheduler;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.paper.platform.PaperMotdPlaceholderResolver;
import com.betterlanbroadcasterx.paper.platform.PaperServerStatusProvider;
import com.betterlanbroadcasterx.paper.platform.RuntimeEnvironmentDetector;
import com.betterlanbroadcasterx.paper.platform.ServerRuntimeFlavor;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaperSchedulerAndFoliaTest {

    @Test
    void runtimeEnvironmentDetectorClassifiesFoliaPurpurPaperAndBukkit() {
        assertEquals(
                ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.FOLIA_REGIONIZED_SERVER_CLASS::equals).detect()
        );
        assertEquals(
                ServerRuntimeFlavor.PURPUR,
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PURPUR_CONFIG_CLASS::equals).detect()
        );
        assertEquals(
                ServerRuntimeFlavor.PAPER,
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals).detect()
        );
        assertEquals(
                ServerRuntimeFlavor.BUKKIT_COMPATIBLE,
                new RuntimeEnvironmentDetector(name -> false).detect()
        );
    }

    @Test
    void factorySelectsFoliaExperimentalSchedulerAndNeverUsesBukkitScheduler() {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);

        GlobalRegionScheduler global = mock(GlobalRegionScheduler.class);
        AsyncScheduler async = mock(AsyncScheduler.class);
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getAsyncScheduler()).thenReturn(async);

        PaperPlatformScheduler scheduler = PlatformSchedulerFactory.create(
                ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                plugin,
                server,
                BlbxLogger.noop()
        );
        try {
            assertInstanceOf(FoliaExperimentalScheduler.class, scheduler);
            assertTrue(scheduler.isFoliaExperimental());
            verify(server, never()).getScheduler();
        } finally {
            scheduler.close();
        }
    }

    @Test
    void foliaSchedulerFailsExplicitlyWithoutUnsafeFallbackWhenRegionSchedulersUnavailable() {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(server.getGlobalRegionScheduler()).thenReturn(null);
        when(server.getAsyncScheduler()).thenReturn(null);

        assertThrows(
                IllegalStateException.class,
                () -> PlatformSchedulerFactory.create(
                        ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                        plugin,
                        server,
                        BlbxLogger.noop()
                )
        );
        verify(server, never()).getScheduler();
    }

    @Test
    @SuppressWarnings("unchecked")
    void foliaSchedulerRoutesGlobalAndPlayerTasksToCorrectSchedulersAndCancelsOnClose() {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);

        GlobalRegionScheduler global = mock(GlobalRegionScheduler.class);
        AsyncScheduler async = mock(AsyncScheduler.class);
        ScheduledTask globalTask = mock(ScheduledTask.class);
        ScheduledTask entityTask = mock(ScheduledTask.class);
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getAsyncScheduler()).thenReturn(async);

        AtomicBoolean globalRan = new AtomicBoolean(false);
        when(global.run(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(globalTask);
            return globalTask;
        });

        Player player = mock(Player.class);
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        when(player.isOnline()).thenReturn(true);
        when(player.getName()).thenReturn("Alex");
        when(player.getScheduler()).thenReturn(entityScheduler);

        AtomicBoolean entityRan = new AtomicBoolean(false);
        when(entityScheduler.run(eq(plugin), any(Consumer.class), any(Runnable.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(entityTask);
            return entityTask;
        });

        FoliaExperimentalScheduler scheduler = new FoliaExperimentalScheduler(plugin, server, BlbxLogger.noop());
        scheduler.runGlobal(() -> globalRan.set(true));
        scheduler.runForPlayer(player, () -> entityRan.set(true));

        assertTrue(globalRan.get());
        assertTrue(entityRan.get());
        verify(server, never()).getScheduler();

        // Missing entity scheduler must safely abort without running on wrong thread
        Player detachedPlayer = mock(Player.class);
        when(detachedPlayer.getName()).thenReturn("Detached");
        when(detachedPlayer.getScheduler()).thenReturn(null);
        AtomicBoolean detachedRan = new AtomicBoolean(false);
        scheduler.runForPlayer(detachedPlayer, () -> detachedRan.set(true));
        assertFalse(detachedRan.get());

        // Close cancels tasks cleanly
        ScheduledTaskHandle periodic = scheduler.scheduleAtFixedRate(() -> {
        }, Duration.ofSeconds(10), Duration.ofSeconds(10));
        scheduler.close();

        assertTrue(periodic.isCancelled());
        verify(async).cancelTasks(plugin);
        verify(global).cancelTasks(plugin);
        assertThrows(IllegalStateException.class,
                () -> scheduler.scheduleAtFixedRate(() -> {
                }, Duration.ofMillis(10), Duration.ofMillis(10)));
    }

    @Test
    void paperServerSchedulerExecutesHandlesExceptionsCancelsAndClosesCleanly() throws Exception {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        BukkitScheduler bukkitScheduler = mock(BukkitScheduler.class);
        BukkitTask syncTask = mock(BukkitTask.class);

        when(plugin.isEnabled()).thenReturn(true);
        when(server.isPrimaryThread()).thenReturn(false);
        when(server.getScheduler()).thenReturn(bukkitScheduler);
        when(bukkitScheduler.runTask(eq(plugin), any(Runnable.class))).thenReturn(syncTask);

        AtomicInteger errorCount = new AtomicInteger(0);
        BlbxLogger countingLogger = new BlbxLogger() {
            @Override
            public void info(String message) {
            }

            @Override
            public void warn(String message) {
            }

            @Override
            public void warn(String message, Throwable throwable) {
            }

            @Override
            public void error(String message) {
                errorCount.incrementAndGet();
            }

            @Override
            public void error(String message, Throwable throwable) {
                errorCount.incrementAndGet();
            }

            @Override
            public void debug(String message) {
            }
        };

        PaperServerScheduler scheduler = new PaperServerScheduler(plugin, server, countingLogger);
        assertFalse(scheduler.isFoliaExperimental());

        // Sync task scheduled and tracked
        scheduler.runGlobal(() -> {
        });
        verify(bukkitScheduler).runTask(eq(plugin), any(Runnable.class));

        // Async task executes and exception is logged without terminating worker
        CountDownLatch latch = new CountDownLatch(1);
        scheduler.runAsync(() -> {
            throw new IllegalStateException("Boom");
        });
        scheduler.runAsync(latch::countDown);
        assertTrue(latch.await(3, TimeUnit.SECONDS));
        assertEquals(1, errorCount.get());

        // Periodic task is cancelled on close
        ScheduledTaskHandle periodic = scheduler.scheduleAtFixedRate(() -> {
        }, Duration.ofSeconds(5), Duration.ofSeconds(5));
        scheduler.close();

        assertTrue(periodic.isCancelled());
        verify(syncTask).cancel();
        assertThrows(IllegalStateException.class,
                () -> scheduler.scheduleAtFixedRate(() -> {
                }, Duration.ofMillis(10), Duration.ofMillis(10)));
    }

    @Test
    void paperServerStatusProviderTracksOnlineCountLockFree() {
        PaperServerStatusProvider provider = new PaperServerStatusProvider(1, 20, 25565);
        assertEquals(1, provider.placeholderContext().onlinePlayers());
        assertEquals(20, provider.placeholderContext().maxPlayers());
        assertEquals(25565, provider.detectedServerPort());

        provider.onPlayerJoin(mock(PlayerJoinEvent.class));
        assertEquals(2, provider.placeholderContext().onlinePlayers());

        provider.onPlayerQuit(mock(PlayerQuitEvent.class));
        provider.onPlayerQuit(mock(PlayerQuitEvent.class));
        provider.onPlayerQuit(mock(PlayerQuitEvent.class));
        assertEquals(0, provider.placeholderContext().onlinePlayers());
    }

    @Test
    void paperMotdPlaceholderResolverSupportsCorePlaceholdersLegacyAndMiniMessage() {
        PaperMotdPlaceholderResolver resolver = new PaperMotdPlaceholderResolver(BlbxLogger.noop());
        PlaceholderContext ctx = new PlaceholderContext(4, 20);

        assertEquals("§aLAN Server §7(4/20)", resolver.resolve("&aLAN Server &7({online}/{max})", ctx));

        String miniMessageResult = resolver.resolve("<green>LAN</green> ({online}/{max})", ctx);
        assertTrue(miniMessageResult.contains("LAN"));
        assertTrue(miniMessageResult.contains("(4/20)"));
        assertTrue(miniMessageResult.contains("§"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void foliaTaskTrackingHandlesImmediateAndDelayedCompletionAndExceptionsWithoutLeaks() {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);

        GlobalRegionScheduler global = mock(GlobalRegionScheduler.class);
        AsyncScheduler async = mock(AsyncScheduler.class);
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getAsyncScheduler()).thenReturn(async);

        // Immediate synchronous execution BEFORE run() returns ScheduledTask
        ScheduledTask immediateGlobal = mock(ScheduledTask.class);
        when(global.run(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(immediateGlobal);
            return immediateGlobal;
        });

        ScheduledTask immediateAsync = mock(ScheduledTask.class);
        when(async.runNow(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(immediateAsync);
            return immediateAsync;
        });

        Player player = mock(Player.class);
        EntityScheduler entityScheduler = mock(EntityScheduler.class);
        when(player.isOnline()).thenReturn(true);
        when(player.getName()).thenReturn("Steve");
        when(player.getScheduler()).thenReturn(entityScheduler);

        ScheduledTask immediateEntity = mock(ScheduledTask.class);
        when(entityScheduler.run(eq(plugin), any(Consumer.class), any(Runnable.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            consumer.accept(immediateEntity);
            return immediateEntity;
        });

        FoliaExperimentalScheduler scheduler = new FoliaExperimentalScheduler(plugin, server, BlbxLogger.noop());
        try {
            scheduler.runGlobal(() -> {
            });
            scheduler.runFoliaAsync(() -> {
            });
            scheduler.runForPlayer(player, () -> {
            });
            // Even when tasks throw RuntimeException, slot must be cleaned up
            scheduler.runGlobal(() -> {
                throw new IllegalStateException("Expected test error");
            });

            assertEquals(0, scheduler.trackedFoliaTaskCount());

            // Now test delayed execution: hold callbacks, verify tracked count = 2, then run -> 0
            java.util.List<Consumer<ScheduledTask>> deferredCallbacks = new java.util.ArrayList<>();
            ScheduledTask delayed1 = mock(ScheduledTask.class);
            ScheduledTask delayed2 = mock(ScheduledTask.class);
            when(global.run(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
                deferredCallbacks.add(invocation.getArgument(1));
                return delayed1;
            });
            when(async.runNow(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
                deferredCallbacks.add(invocation.getArgument(1));
                return delayed2;
            });

            scheduler.runGlobal(() -> {
            });
            scheduler.runFoliaAsync(() -> {
            });
            assertEquals(2, scheduler.trackedFoliaTaskCount());

            deferredCallbacks.get(0).accept(delayed1);
            assertEquals(1, scheduler.trackedFoliaTaskCount());
            deferredCallbacks.get(1).accept(delayed2);
            assertEquals(0, scheduler.trackedFoliaTaskCount());

            // Entity retired callback cleans up tracked slot
            when(entityScheduler.run(eq(plugin), any(Consumer.class), any(Runnable.class))).thenAnswer(invocation -> {
                Runnable retired = invocation.getArgument(2);
                retired.run();
                return null;
            });
            scheduler.runForPlayer(player, () -> {
            });
            assertEquals(0, scheduler.trackedFoliaTaskCount());
        } finally {
            scheduler.close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void foliaTaskTrackingCancelsTaskWhenCloseRacesWithRegistrationAndCompletingMidRegistration() throws Exception {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);

        GlobalRegionScheduler global = mock(GlobalRegionScheduler.class);
        AsyncScheduler async = mock(AsyncScheduler.class);
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getAsyncScheduler()).thenReturn(async);

        FoliaExperimentalScheduler scheduler = new FoliaExperimentalScheduler(plugin, server, BlbxLogger.noop());

        // Scenario A: task finishes on another thread right during registration before run() returns
        ScheduledTask concurrentTask = mock(ScheduledTask.class);
        when(async.runNow(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            Consumer<ScheduledTask> consumer = invocation.getArgument(1);
            CountDownLatch completed = new CountDownLatch(1);
            Thread worker = new Thread(() -> {
                consumer.accept(concurrentTask);
                completed.countDown();
            });
            worker.start();
            assertTrue(completed.await(3, TimeUnit.SECONDS));
            return concurrentTask;
        });

        scheduler.runFoliaAsync(() -> {
        });
        assertEquals(0, scheduler.trackedFoliaTaskCount());
        verify(concurrentTask, never()).cancel();

        // Scenario B: close() executes concurrently BEFORE global.run() returns ScheduledTask
        ScheduledTask racingTask = mock(ScheduledTask.class);
        when(global.run(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            scheduler.close();
            return racingTask;
        });

        scheduler.runGlobal(() -> {
        });
        assertEquals(0, scheduler.trackedFoliaTaskCount());
        verify(racingTask, org.mockito.Mockito.times(1)).cancel();

        // Repeated close() must remain idempotent
        scheduler.close();
        verify(racingTask, org.mockito.Mockito.times(1)).cancel();
    }
}
