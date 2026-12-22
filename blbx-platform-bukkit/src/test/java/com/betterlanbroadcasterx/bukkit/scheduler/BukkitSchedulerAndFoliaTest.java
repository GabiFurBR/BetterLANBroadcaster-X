package com.betterlanbroadcasterx.bukkit.scheduler;

import com.betterlanbroadcasterx.bukkit.compat.paper.FoliaRegionScheduler;
import com.betterlanbroadcasterx.bukkit.compat.paper.PaperMiniMessageBridge;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bukkit.platform.BukkitServerStatusProvider;
import com.betterlanbroadcasterx.bukkit.platform.RuntimeEnvironmentDetector;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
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
import java.util.ArrayList;
import java.util.List;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BukkitSchedulerAndFoliaTest {

    @Test
    void runtimeEnvironmentDetectorClassifiesFoliaPurpurPaperSpigotAndBukkit() {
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
                ServerRuntimeFlavor.SPIGOT,
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.SPIGOT_CONFIG_CLASS::equals).detect()
        );
        assertEquals(
                ServerRuntimeFlavor.BUKKIT,
                new RuntimeEnvironmentDetector(name -> false).detect()
        );
    }

    @Test
    void factorySelectsFoliaRegionSchedulerAndNeverUsesBukkitScheduler() {
        Server server = mock(Server.class);
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);

        GlobalRegionScheduler global = mock(GlobalRegionScheduler.class);
        AsyncScheduler async = mock(AsyncScheduler.class);
        when(server.getGlobalRegionScheduler()).thenReturn(global);
        when(server.getAsyncScheduler()).thenReturn(async);

        BukkitPlatformScheduler scheduler = PlatformSchedulerFactory.create(
                ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                plugin,
                server,
                BlbxLogger.noop()
        );
        try {
            assertInstanceOf(FoliaRegionScheduler.class, scheduler);
            assertTrue(scheduler.isFolia());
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

        FoliaRegionScheduler scheduler = new FoliaRegionScheduler(plugin, server, BlbxLogger.noop());
        scheduler.runGlobal(() -> globalRan.set(true));
        scheduler.runForPlayer(player, () -> entityRan.set(true));

        assertTrue(globalRan.get());
        assertTrue(entityRan.get());
        verify(server, never()).getScheduler();

        Player detachedPlayer = mock(Player.class);
        when(detachedPlayer.getName()).thenReturn("Detached");
        when(detachedPlayer.getScheduler()).thenReturn(null);
        AtomicBoolean detachedRan = new AtomicBoolean(false);
        scheduler.runForPlayer(detachedPlayer, () -> detachedRan.set(true));
        assertFalse(detachedRan.get());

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
    void bukkitMainThreadSchedulerExecutesHandlesExceptionsCancelsAndClosesCleanly() throws Exception {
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

        BukkitMainThreadScheduler scheduler = new BukkitMainThreadScheduler(plugin, server, countingLogger);
        assertFalse(scheduler.isFolia());

        scheduler.runGlobal(() -> {
        });
        verify(bukkitScheduler).runTask(eq(plugin), any(Runnable.class));

        CountDownLatch latch = new CountDownLatch(1);
        scheduler.runAsync(() -> {
            throw new IllegalStateException("Boom");
        });
        scheduler.runAsync(latch::countDown);
        assertTrue(latch.await(3, TimeUnit.SECONDS));
        assertEquals(1, errorCount.get());

        ScheduledTaskHandle periodic = scheduler.scheduleAtFixedRate(() -> {
        }, Duration.ofSeconds(5), Duration.ofSeconds(5));
        scheduler.close();

        assertTrue(periodic.isCancelled());
        verify(syncTask).cancel();
        assertEquals(0, scheduler.trackedSyncTaskCount());
        assertThrows(IllegalStateException.class,
                () -> scheduler.scheduleAtFixedRate(() -> {
                }, Duration.ofMillis(10), Duration.ofMillis(10)));
    }

    @Test
    void bukkitServerStatusProviderTracksOnlineCountLockFree() {
        BukkitServerStatusProvider provider = new BukkitServerStatusProvider(1, 20, 25565);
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
    void bukkitServerStatusProviderAcceptsIpv6UnlessServerIpIsSet() {
        Server server = mock(Server.class);
        when(server.getIp()).thenReturn("");
        assertTrue(new BukkitServerStatusProvider(server).acceptsIpv6());

        when(server.getIp()).thenReturn("192.168.0.10");
        assertFalse(new BukkitServerStatusProvider(server).acceptsIpv6());
    }

    @Test
    void motdResolverSupportsLegacyWithoutAdventureAndMiniMessageWithBridge() {
        PlaceholderContext ctx = new PlaceholderContext(4, 20);

        BukkitMotdPlaceholderResolver spigotResolver = new BukkitMotdPlaceholderResolver();
        assertEquals("§aLAN Server §7(4/20)", spigotResolver.resolve("&aLAN Server &7({online}/{max})", ctx));

        BukkitMotdPlaceholderResolver paperResolver = new BukkitMotdPlaceholderResolver(
                new CorePlaceholderResolver(),
                null,
                new PaperMiniMessageBridge(),
                BlbxLogger.noop()
        );
        String miniMessageResult = paperResolver.resolve("<green>LAN</green> ({online}/{max})", ctx);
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

        FoliaRegionScheduler scheduler = new FoliaRegionScheduler(plugin, server, BlbxLogger.noop());
        try {
            scheduler.runGlobal(() -> {
            });
            scheduler.runFoliaAsync(() -> {
            });
            scheduler.runForPlayer(player, () -> {
            });
            scheduler.runGlobal(() -> {
                throw new IllegalStateException("Expected test error");
            });

            assertEquals(0, scheduler.trackedFoliaTaskCount());

            List<Consumer<ScheduledTask>> deferredCallbacks = new ArrayList<>();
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

        FoliaRegionScheduler scheduler = new FoliaRegionScheduler(plugin, server, BlbxLogger.noop());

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

        ScheduledTask racingTask = mock(ScheduledTask.class);
        when(global.run(eq(plugin), any(Consumer.class))).thenAnswer(invocation -> {
            scheduler.close();
            return racingTask;
        });

        scheduler.runGlobal(() -> {
        });
        assertEquals(0, scheduler.trackedFoliaTaskCount());
        verify(racingTask, times(1)).cancel();

        scheduler.close();
        verify(racingTask, times(1)).cancel();
    }
}
