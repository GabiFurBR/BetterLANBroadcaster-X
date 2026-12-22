package com.betterlanbroadcasterx.velocity.scheduler;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.velocity.platform.VelocityMotdPlaceholderResolver;
import com.betterlanbroadcasterx.velocity.platform.VelocityServerStatusProvider;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.config.ProxyConfig;
import com.velocitypowered.api.scheduler.ScheduledTask;
import com.velocitypowered.api.scheduler.Scheduler;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VelocitySchedulerAndPlatformTest {

    @Test
    void schedulerTracksImmediateDelayedConcurrentAndRacingShutdownTasksWithoutLeaks() throws Exception {
        ProxyServer proxy = mock(ProxyServer.class);
        Scheduler velocityScheduler = mock(Scheduler.class);
        when(proxy.getScheduler()).thenReturn(velocityScheduler);

        AtomicInteger errors = new AtomicInteger(0);
        BlbxLogger logger = new BlbxLogger() {
            @Override
            public void info(String message) {
            }

            @Override
            public void warn(String message) {
            }

            @Override
            public void warn(String message, Throwable cause) {
            }

            @Override
            public void error(String message) {
                errors.incrementAndGet();
            }

            @Override
            public void error(String message, Throwable cause) {
                errors.incrementAndGet();
            }

            @Override
            public void debug(String message) {
            }
        };

        Object plugin = new Object();
        VelocityPlatformScheduler scheduler = new VelocityPlatformScheduler(plugin, proxy, logger);

        // 1. Immediate synchronous completion inside schedule()
        ScheduledTask immediateHandle = mock(ScheduledTask.class);
        when(velocityScheduler.buildTask(any(), any(Runnable.class))).thenAnswer(inv -> {
            Runnable runnable = inv.getArgument(1);
            Scheduler.TaskBuilder builder = mock(Scheduler.TaskBuilder.class);
            when(builder.schedule()).thenAnswer(s -> {
                runnable.run();
                return immediateHandle;
            });
            return builder;
        });

        scheduler.runProxyAsync(() -> {
        });
        scheduler.runProxyAsync(() -> {
            throw new IllegalStateException("Expected proxy task error");
        });
        assertEquals(0, scheduler.trackedProxyTaskCount());
        assertEquals(1, errors.get());

        // 2. Delayed task + explicit cancel
        List<Runnable> delayedRunnables = new ArrayList<>();
        ScheduledTask delayedHandle = mock(ScheduledTask.class);
        when(velocityScheduler.buildTask(any(), any(Runnable.class))).thenAnswer(inv -> {
            delayedRunnables.add(inv.getArgument(1));
            Scheduler.TaskBuilder builder = mock(Scheduler.TaskBuilder.class);
            when(builder.delay(anyLong(), any(TimeUnit.class))).thenReturn(builder);
            when(builder.repeat(anyLong(), any(TimeUnit.class))).thenReturn(builder);
            when(builder.schedule()).thenReturn(delayedHandle);
            return builder;
        });

        ScheduledTaskHandle periodicHandle = scheduler.scheduleProxyPeriodic(() -> {
        }, Duration.ofSeconds(1), Duration.ofSeconds(5));
        assertEquals(1, scheduler.trackedProxyTaskCount());
        periodicHandle.cancel();
        assertTrue(periodicHandle.isCancelled());
        assertEquals(0, scheduler.trackedProxyTaskCount());
        verify(delayedHandle, times(1)).cancel();

        // 3. Task completing concurrently on another thread mid-registration
        ScheduledTask concurrentHandle = mock(ScheduledTask.class);
        when(velocityScheduler.buildTask(any(), any(Runnable.class))).thenAnswer(inv -> {
            Runnable runnable = inv.getArgument(1);
            Scheduler.TaskBuilder builder = mock(Scheduler.TaskBuilder.class);
            when(builder.schedule()).thenAnswer(s -> {
                CountDownLatch done = new CountDownLatch(1);
                new Thread(() -> {
                    runnable.run();
                    done.countDown();
                }).start();
                assertTrue(done.await(3, TimeUnit.SECONDS));
                return concurrentHandle;
            });
            return builder;
        });

        scheduler.runProxyAsync(() -> {
        });
        assertEquals(0, scheduler.trackedProxyTaskCount());
        verify(concurrentHandle, never()).cancel();

        // 4. Worker async execution survives exception
        CountDownLatch workerLatch = new CountDownLatch(1);
        scheduler.runAsync(() -> {
            throw new IllegalStateException("Worker boom");
        });
        scheduler.runAsync(workerLatch::countDown);
        assertTrue(workerLatch.await(3, TimeUnit.SECONDS));
        assertEquals(2, errors.get());

        // 5. Concurrent close() racing with schedule() cancels newly returned handle idempotently
        ScheduledTask racingHandle = mock(ScheduledTask.class);
        when(velocityScheduler.buildTask(any(), any(Runnable.class))).thenAnswer(inv -> {
            Scheduler.TaskBuilder builder = mock(Scheduler.TaskBuilder.class);
            when(builder.schedule()).thenAnswer(s -> {
                scheduler.close();
                return racingHandle;
            });
            return builder;
        });

        scheduler.runProxyAsync(() -> {
        });
        assertEquals(0, scheduler.trackedProxyTaskCount());
        verify(racingHandle, times(1)).cancel();

        // Repeated close is idempotent and further scheduling throws
        scheduler.close();
        verify(racingHandle, times(1)).cancel();
        assertThrows(IllegalStateException.class,
                () -> scheduler.scheduleAtFixedRate(() -> {
                }, Duration.ofMillis(10), Duration.ofMillis(10)));
    }

    @Test
    void statusProviderReadsRealProxyOnlineMaxAndBoundPortWithoutInventingValues() {
        ProxyServer proxy = mock(ProxyServer.class);
        ProxyConfig config = mock(ProxyConfig.class);
        when(proxy.getPlayerCount()).thenReturn(17);
        when(proxy.getConfiguration()).thenReturn(config);
        when(config.getShowMaxPlayers()).thenReturn(250);
        when(proxy.getBoundAddress()).thenReturn(new InetSocketAddress("0.0.0.0", 25577));

        VelocityServerStatusProvider provider = new VelocityServerStatusProvider(proxy);
        PlaceholderContext ctx = provider.placeholderContext();
        assertEquals(17, ctx.onlinePlayers());
        assertEquals(250, ctx.maxPlayers());
        assertEquals(25577, provider.detectedServerPort());

        // When proxy config or bound address is unavailable, returns 0 instead of guessing 25565
        ProxyServer unconfigured = mock(ProxyServer.class);
        when(unconfigured.getPlayerCount()).thenReturn(0);
        when(unconfigured.getConfiguration()).thenReturn(null);
        when(unconfigured.getBoundAddress()).thenReturn(null);

        VelocityServerStatusProvider fallbackProvider = new VelocityServerStatusProvider(unconfigured);
        assertEquals(0, fallbackProvider.placeholderContext().maxPlayers());
        assertEquals(0, fallbackProvider.detectedServerPort());
    }

    @Test
    void statusProviderAcceptsIpv6UnlessTheProxyIsBoundToOneAddress() {
        ProxyServer proxy = mock(ProxyServer.class);
        VelocityServerStatusProvider provider = new VelocityServerStatusProvider(proxy);

        when(proxy.getBoundAddress()).thenReturn(new InetSocketAddress("0.0.0.0", 25577));
        assertTrue(provider.acceptsIpv6());

        when(proxy.getBoundAddress()).thenReturn(new InetSocketAddress("192.168.0.10", 25577));
        assertFalse(provider.acceptsIpv6());
    }

    @Test
    void motdResolverSupportsCorePlaceholdersLegacyCodesAndMiniMessage() {
        VelocityMotdPlaceholderResolver resolver = new VelocityMotdPlaceholderResolver(new CorePlaceholderResolver(), BlbxLogger.noop());
        PlaceholderContext ctx = new PlaceholderContext(9, 100);

        assertEquals("§bProxy LAN §7(9/100)", resolver.resolve("&bProxy LAN &7({online}/{max})", ctx));

        String miniMessage = resolver.resolve("<gold>Velocity</gold> ({online}/{max})", ctx);
        assertTrue(miniMessage.contains("Velocity"));
        assertTrue(miniMessage.contains("(9/100)"));
        assertTrue(miniMessage.contains("§"));
    }
}
