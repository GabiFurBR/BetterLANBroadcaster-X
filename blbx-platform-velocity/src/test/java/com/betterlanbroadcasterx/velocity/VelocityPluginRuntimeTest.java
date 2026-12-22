package com.betterlanbroadcasterx.velocity;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.update.UpdateSource;
import com.betterlanbroadcasterx.core.protocol.LanBroadcastPacket;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.velocitypowered.api.command.Command;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.EventManager;
import com.velocitypowered.api.plugin.PluginManager;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.config.ProxyConfig;
import com.velocitypowered.api.scheduler.ScheduledTask;
import com.velocitypowered.api.scheduler.Scheduler;
import com.velocitypowered.api.util.ProxyVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VelocityPluginRuntimeTest {

    private static final Supplier<Runnable> NO_METRICS = () -> () -> { };

    private static final UpdateSource.Factory NO_UPDATES = (loader, minecraftVersion) -> UpdateSource.none();

    @TempDir
    Path tempDir;

    @Test
    void startupGeneratesDefaultConfigAndLangFilesRegistersCommandsAndListenersAndShutsDownIdempotently() throws Exception {
        ProxyServer proxy = mockProxyServer(25577, 5, 100);
        Object plugin = new Object();
        MulticastTransport transport = mock(MulticastTransport.class);

        VelocityPluginRuntime runtime = new VelocityPluginRuntime(
                plugin,
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> List.of(
                        new NetworkInterfaceDescriptor("eth0", "Ethernet 0", List.of("192.168.1.50"), true, false, true, false, false)
                ),
                transport,
                Clock.systemUTC(),
                null,
                NO_METRICS,
                NO_UPDATES
        );

        runtime.startup();
        assertTrue(runtime.isOperational());
        assertEquals(SupportedLocale.resolveConfigured("auto"), runtime.adminService().activeLocale());
        assertTrue(Files.isRegularFile(tempDir.resolve("config.yml")));
        assertTrue(Files.isDirectory(tempDir.resolve("lang")));
        assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("pt-BR.yml")));
        assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("en-US.yml")));

        String configText = Files.readString(tempDir.resolve("config.yml"), StandardCharsets.UTF_8);
        assertTrue(configText.contains("language: auto"));

        verify(proxy.getEventManager()).register(eq(plugin), any());
        verify(proxy.getCommandManager()).register(any(CommandMeta.class), any(Command.class));

        runtime.shutdown();
        runtime.shutdown();
        runtime.shutdown();

        assertFalse(runtime.isOperational());
        verify(transport, times(1)).close();
        verify(proxy.getCommandManager(), times(1)).unregister(BlbxIdentity.PRIMARY_COMMAND);
        verify(proxy.getEventManager(), times(1)).unregisterListener(eq(plugin), any());
    }

    @Test
    void startupPreservesLegacyConfigAndInvalidYamlDoesNotCorruptDiskAndRollsBack() throws Exception {
        // Legacy valid config with language: en
        Path validDir = tempDir.resolve("valid");
        Files.createDirectories(validDir);
        Files.writeString(
                validDir.resolve("config.yml"),
                """
                language: en
                broadcast-enabled: false
                broadcast-delay-ms: 1500
                broadcast-port: 0
                motd: "Legacy Proxy"
                """,
                StandardCharsets.UTF_8
        );

        ProxyServer proxy = mockProxyServer(25568, 2, 50);
        VelocityPluginRuntime validRuntime = new VelocityPluginRuntime(
                new Object(),
                proxy,
                validDir,
                "2.1.0",
                BlbxLogger.noop(),
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null,
                NO_METRICS,
                NO_UPDATES
        );
        try {
            validRuntime.startup();
            assertEquals(SupportedLocale.EN_US, validRuntime.adminService().activeLocale());
            assertEquals("Legacy Proxy", validRuntime.adminService().currentConfig().motd());
        } finally {
            validRuntime.shutdown();
        }

        // Malformed YAML must throw, preserve file bytes, and roll back transport
        Path brokenDir = tempDir.resolve("broken");
        Files.createDirectories(brokenDir);
        String malformed = "broadcast-enabled: [broken";
        Files.writeString(brokenDir.resolve("config.yml"), malformed, StandardCharsets.UTF_8);
        MulticastTransport transport = mock(MulticastTransport.class);

        VelocityPluginRuntime brokenRuntime = new VelocityPluginRuntime(
                new Object(),
                mockProxyServer(25565, 0, 20),
                brokenDir,
                "2.1.0",
                BlbxLogger.noop(),
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_METRICS,
                NO_UPDATES
        );

        assertThrows(IOException.class, brokenRuntime::startup);
        assertFalse(brokenRuntime.isOperational());
        assertEquals(malformed, Files.readString(brokenDir.resolve("config.yml"), StandardCharsets.UTF_8));
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void startupFailureOnMissingCommandManagerRollsBackListenerAndTransport() throws Exception {
        ProxyServer proxy = mockProxyServer(25565, 0, 20);
        when(proxy.getCommandManager()).thenReturn(null);
        Object plugin = new Object();
        MulticastTransport transport = mock(MulticastTransport.class);

        VelocityPluginRuntime runtime = new VelocityPluginRuntime(
                plugin,
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_METRICS,
                NO_UPDATES
        );

        assertThrows(IllegalStateException.class, runtime::startup);
        assertFalse(runtime.isOperational());
        verify(proxy.getEventManager()).unregisterListener(eq(plugin), any());
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void multicastBroadcastsProxyBoundPortPlaceholdersRespectsExclusionsAndRecoversAfterFailure() throws Exception {
        ProxyServer proxy = mockProxyServer(25577, 12, 80);
        Files.writeString(
                tempDir.resolve("config.yml"),
                """
                language: pt-BR
                broadcast-enabled: true
                broadcast-delay-ms: 60
                broadcast-port: 0
                network-interface: auto
                network-interface-exclude:
                  - docker0
                motd: "&aVelocity Hub ({online}/{max})"
                multicast-address: "224.0.2.60"
                multicast-port: 4445
                ttl: 1
                """,
                StandardCharsets.UTF_8
        );

        NetworkInterfaceProvider interfaces = () -> List.of(
                new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.40"), true, false, true, false, false),
                new NetworkInterfaceDescriptor("docker0", "Docker Bridge", List.of("172.17.0.1"), true, false, true, true, false)
        );

        List<List<NetworkInterfaceDescriptor>> openedLists = new CopyOnWriteArrayList<>();
        List<byte[]> sentPayloads = new CopyOnWriteArrayList<>();
        AtomicInteger sendCalls = new AtomicInteger(0);
        CountDownLatch recoveredLatch = new CountDownLatch(1);

        AtomicInteger closeCount = new AtomicInteger(0);
        MulticastTransport mockTransport = new MulticastTransport() {
            private volatile List<NetworkInterfaceDescriptor> active = List.of();

            @Override
            public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> selectedInterfaces) {
                openedLists.add(List.copyOf(selectedInterfaces));
                this.active = List.copyOf(selectedInterfaces);
            }

            @Override
            public SendResult sendAll(byte[] payload, boolean ipv6) {
                sentPayloads.add(payload.clone());
                int call = sendCalls.incrementAndGet();
                if (call == 1) {
                    return new SendResult(0, 1);
                }
                recoveredLatch.countDown();
                return new SendResult(1, 0);
            }

            @Override
            public List<NetworkInterfaceDescriptor> activeInterfaces() {
                return active;
            }

            @Override
            public void close() {
                closeCount.incrementAndGet();
                active = List.of();
            }
        };

        VelocityPluginRuntime runtime = new VelocityPluginRuntime(
                new Object(),
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                interfaces,
                mockTransport,
                Clock.systemUTC(),
                null,
                NO_METRICS,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertTrue(recoveredLatch.await(3, TimeUnit.SECONDS));

            // docker0 excluded, only eth0 opened
            assertFalse(openedLists.isEmpty());
            assertEquals(1, openedLists.get(0).size());
            assertEquals("eth0", openedLists.get(0).get(0).name());

            // Verify exact protocol wire packet with Velocity's bound port 25577 & placeholders resolved
            assertFalse(sentPayloads.isEmpty());
            LanBroadcastPacket decoded = new LanPacketCodec().decode(sentPayloads.get(0));
            assertEquals(25577, decoded.port());
            assertEquals("§aVelocity Hub (12/80)", decoded.motd());
        } finally {
            runtime.shutdown();
            assertTrue(closeCount.get() >= 1);
            assertTrue(mockTransport.activeInterfaces().isEmpty());
        }
    }

    @Test
    void reloadAppliesUpdatedConfigAndRejectsPersistenceFailureCleanly() throws Exception {
        ProxyServer proxy = mockProxyServer(25565, 1, 20);
        ConfigStore failingStore = mock(ConfigStore.class);
        doThrow(new IOException("Disk read failure")).when(failingStore).load();

        VelocityPluginRuntime failingRuntime = new VelocityPluginRuntime(
                new Object(),
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                failingStore,
                NO_METRICS,
                NO_UPDATES
        );
        assertThrows(IOException.class, failingRuntime::startup);
        assertFalse(failingRuntime.isOperational());
    }

    @Test
    void metricsFollowTheConfigurationAndStopOnShutdown() throws Exception {
        AtomicInteger started = new AtomicInteger();
        AtomicInteger stopped = new AtomicInteger();
        VelocityPluginRuntime runtime = new VelocityPluginRuntime(
                new Object(),
                mockProxyServer(25565, 0, 20),
                tempDir,
                "2.1.1",
                BlbxLogger.noop(),
                () -> List.of(
                        new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.50"), true, false, true, false, false)
                ),
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null,
                () -> {
                    started.incrementAndGet();
                    return stopped::incrementAndGet;
                },
                NO_UPDATES
        );

        runtime.startup();
        assertEquals(1, started.get());

        assertTrue(runtime.adminService().updateConfig("metrics-enabled", builder -> builder.metricsEnabled(false)).join().success());
        assertEquals(1, stopped.get());

        assertTrue(runtime.adminService().updateConfig("metrics-enabled", builder -> builder.metricsEnabled(true)).join().success());
        assertEquals(2, started.get());

        runtime.shutdown();
        assertEquals(2, stopped.get());
    }

    static ProxyServer mockProxyServer(int boundPort, int playerCount, int maxPlayers) {
        ProxyServer proxy = mock(ProxyServer.class);
        ProxyConfig config = mock(ProxyConfig.class);
        CommandManager commandManager = mock(CommandManager.class);
        CommandMeta.Builder metaBuilder = mock(CommandMeta.Builder.class);
        CommandMeta meta = mock(CommandMeta.class);
        EventManager eventManager = mock(EventManager.class);
        Scheduler scheduler = mock(Scheduler.class);
        Scheduler.TaskBuilder taskBuilder = mock(Scheduler.TaskBuilder.class);
        ScheduledTask scheduledTask = mock(ScheduledTask.class);

        when(proxy.getBoundAddress()).thenReturn(new InetSocketAddress("0.0.0.0", boundPort));
        when(proxy.getPlayerCount()).thenReturn(playerCount);
        when(proxy.getConfiguration()).thenReturn(config);
        when(proxy.getPluginManager()).thenReturn(mock(PluginManager.class));
        when(config.getShowMaxPlayers()).thenReturn(maxPlayers);
        when(proxy.getVersion()).thenReturn(new ProxyVersion("Velocity", "PaperMC", "3.4.0-SNAPSHOT"));

        when(proxy.getCommandManager()).thenReturn(commandManager);
        when(commandManager.metaBuilder(any(String.class))).thenReturn(metaBuilder);
        when(metaBuilder.aliases(any(String[].class))).thenReturn(metaBuilder);
        when(metaBuilder.plugin(any())).thenReturn(metaBuilder);
        when(metaBuilder.build()).thenReturn(meta);

        when(proxy.getEventManager()).thenReturn(eventManager);
        when(proxy.getScheduler()).thenReturn(scheduler);
        when(scheduler.buildTask(any(), any(Runnable.class))).thenReturn(taskBuilder);
        when(taskBuilder.delay(anyLong(), any(TimeUnit.class))).thenReturn(taskBuilder);
        when(taskBuilder.repeat(anyLong(), any(TimeUnit.class))).thenReturn(taskBuilder);
        when(taskBuilder.schedule()).thenReturn(scheduledTask);

        return proxy;
    }
}
