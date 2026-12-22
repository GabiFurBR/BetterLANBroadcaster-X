package com.betterlanbroadcasterx.bungee;

import com.betterlanbroadcasterx.bungee.platform.BungeeMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bungee.platform.BungeeServerStatusProvider;
import com.betterlanbroadcasterx.bungee.scheduler.BungeePlatformScheduler;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.menu.MenuActionType;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.update.UpdateSource;
import com.betterlanbroadcasterx.core.protocol.LanBroadcastPacket;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.ProxyConfig;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.config.ListenerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.PluginManager;
import net.md_5.bungee.api.scheduler.ScheduledTask;
import net.md_5.bungee.api.scheduler.TaskScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BungeeAdapterTest {

    private static final UpdateSource.Factory NO_UPDATES = (loader, minecraftVersion) -> UpdateSource.none();

    @TempDir
    Path tempDir;

    @Test
    void startupGeneratesDefaultConfigRegistersCommandAndListenerAndShutsDownIdempotently() throws Exception {
        ProxyServer proxy = mockBungeeProxy("BungeeCord", 25570, 6, 120);
        Plugin plugin = mock(Plugin.class);
        MulticastTransport transport = mock(MulticastTransport.class);

        BungeePluginRuntime runtime = new BungeePluginRuntime(
                plugin,
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.30"), true, false, true, false, false)),
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        runtime.startup();
        assertTrue(runtime.isOperational());
        assertEquals(SupportedLocale.resolveConfigured("auto"), runtime.adminService().activeLocale());
        assertTrue(Files.isRegularFile(tempDir.resolve("config.yml")));
        assertTrue(Files.readString(tempDir.resolve("config.yml"), StandardCharsets.UTF_8).contains("language: auto"));
        assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("pt-BR.yml")));

        verify(proxy.getPluginManager(), times(2)).registerListener(eq(plugin), any(Listener.class));
        verify(proxy.getPluginManager()).registerCommand(eq(plugin), any(Command.class));

        runtime.shutdown();
        runtime.shutdown();
        assertFalse(runtime.isOperational());
        verify(transport, times(1)).close();
        verify(proxy.getPluginManager(), times(1)).unregisterCommand(any(Command.class));
        verify(proxy.getPluginManager(), times(2)).unregisterListener(any(Listener.class));
    }

    @Test
    void rollsBackOnMalformedYamlOrMissingPluginManager() throws Exception {
        Path brokenDir = tempDir.resolve("broken");
        Files.createDirectories(brokenDir);
        String malformed = "broadcast-enabled: [broken";
        Files.writeString(brokenDir.resolve("config.yml"), malformed, StandardCharsets.UTF_8);

        MulticastTransport transport = mock(MulticastTransport.class);
        BungeePluginRuntime brokenRuntime = new BungeePluginRuntime(
                mock(Plugin.class),
                mockBungeeProxy("Waterfall", 25565, 0, 50),
                brokenDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        assertThrows(IOException.class, brokenRuntime::startup);
        assertFalse(brokenRuntime.isOperational());
        assertEquals(malformed, Files.readString(brokenDir.resolve("config.yml"), StandardCharsets.UTF_8));
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void multicastBroadcastsListenerPortPlaceholdersAndRecoversCleanly() throws Exception {
        ProxyServer proxy = mockBungeeProxy("Waterfall", 25578, 8, 60);
        Files.writeString(
                tempDir.resolve("config.yml"),
                """
                language: pt-BR
                broadcast-enabled: true
                broadcast-delay-ms: 60
                broadcast-port: 0
                network-interface: auto
                motd: "&bWaterfall LAN ({online}/{max})"
                multicast-address: "224.0.2.60"
                multicast-port: 4445
                ttl: 1
                """,
                StandardCharsets.UTF_8
        );

        List<byte[]> payloads = new CopyOnWriteArrayList<>();
        CountDownLatch sentLatch = new CountDownLatch(1);
        MulticastTransport transport = new MulticastTransport() {
            private volatile List<NetworkInterfaceDescriptor> active = List.of();

            @Override
            public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) {
                active = List.copyOf(interfaces);
            }

            @Override
            public SendResult sendAll(byte[] payload, boolean ipv6) {
                payloads.add(payload.clone());
                sentLatch.countDown();
                return new SendResult(1, 0);
            }

            @Override
            public List<NetworkInterfaceDescriptor> activeInterfaces() {
                return active;
            }

            @Override
            public void close() {
                active = List.of();
            }
        };

        BungeePluginRuntime runtime = new BungeePluginRuntime(
                mock(Plugin.class),
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.30"), true, false, true, false, false)),
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertTrue(sentLatch.await(3, TimeUnit.SECONDS));
            LanBroadcastPacket decoded = new LanPacketCodec().decode(payloads.get(0));
            assertEquals(25578, decoded.port());
            assertEquals("§bWaterfall LAN (8/60)", decoded.motd());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void commandsChatPanelSessionsPermissionsTtlDisconnectAndMotdWorkEndToEnd() throws Exception {
        Instant[] now = {Instant.parse("2026-01-01T12:00:00Z")};
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now[0];
            }
        };

        ProxyServer proxy = mockBungeeProxy("BungeeCord", 25570, 3, 40);
        BungeePluginRuntime runtime = new BungeePluginRuntime(
                mock(Plugin.class),
                proxy,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false)),
                mock(MulticastTransport.class),
                clock,
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();

            // Aliases configured on Bungee Command
            assertEquals(BlbxIdentity.PRIMARY_COMMAND, runtime.commandAdapter().getName());
            assertTrue(List.of(runtime.commandAdapter().getAliases()).containsAll(BlbxIdentity.COMMAND_ALIASES));

            // Unauthorized player denied
            ProxiedPlayer guest = mockPlayer(UUID.randomUUID(), "Guest", false);
            runtime.commandAdapter().execute(guest, new String[]{"start"});
            assertFalse(runtime.commandAdapter().onTabComplete(guest, new String[]{""}).iterator().hasNext());

            // Console executes status & is blocked from menu
            CommandSender console = mock(CommandSender.class);
            when(console.getName()).thenReturn("CONSOLE");
            when(console.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
            runtime.commandAdapter().execute(console, new String[]{"status"});
            runtime.commandAdapter().execute(console, new String[]{"menu"});
            assertEquals(0, runtime.panelSessionManager().activeCount());

            // Authorized player opens interactive chat panel
            ProxiedPlayer admin = mockPlayer(UUID.randomUUID(), "BungeeAdmin", true);
            runtime.commandAdapter().execute(admin, new String[]{"menu"});
            assertEquals(1, runtime.panelSessionManager().activeCount());

            ArgumentCaptor<BaseComponent> msgCaptor = ArgumentCaptor.forClass(BaseComponent.class);
            verify(admin, atLeastOnce()).sendMessage(msgCaptor.capture());
            assertTrue(msgCaptor.getAllValues().stream()
                    .anyMatch(c -> c.getClickEvent() != null && c.getClickEvent().getAction() == ClickEvent.Action.RUN_COMMAND));

            // Navigate to NETWORK_SETTINGS, stage eth0, confirm, save
            var active = runtime.panelSessionManager().getActiveSession(admin.getUniqueId()).orElseThrow();
            int netIdx = active.indexedEntries().entrySet().stream()
                    .filter(e -> e.getValue().action().type() == MenuActionType.NAVIGATE
                            && e.getValue().action().targetSection() == MenuSection.NETWORK_SETTINGS)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow();
            runtime.commandAdapter().execute(admin, new String[]{"menu", Integer.toString(netIdx)});
            flushScheduler(runtime.scheduler());
            active = runtime.panelSessionManager().getActiveSession(admin.getUniqueId()).orElseThrow();
            assertEquals(MenuSection.NETWORK_SETTINGS, active.currentView().section());

            int eth0Idx = active.indexedEntries().entrySet().stream()
                    .filter(e -> e.getValue().action().type() == MenuActionType.STAGE_EDIT
                            && "eth0".equals(e.getValue().action().proposedValue()))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow();
            runtime.commandAdapter().execute(admin, new String[]{"menu", Integer.toString(eth0Idx)});
            flushScheduler(runtime.scheduler());
            runtime.commandAdapter().execute(admin, new String[]{"menu", "confirm"});
            flushScheduler(runtime.scheduler());
            runtime.commandAdapter().execute(admin, new String[]{"menu", "save"});
            flushScheduler(runtime.scheduler());
            assertEquals("eth0", runtime.adminService().currentConfig().networkInterface());

            // MOTD edit via /blb menu motd <text>
            runtime.commandAdapter().execute(admin, new String[]{"menu", "motd", "Bungee", "Hub", "({online}/{max})"});
            flushScheduler(runtime.scheduler());
            runtime.commandAdapter().execute(admin, new String[]{"menu", "save"});
            flushScheduler(runtime.scheduler());
            assertEquals("Bungee Hub ({online}/{max})", runtime.adminService().currentConfig().motd());

            // Disconnect cleans up session
            PlayerDisconnectEvent disconnect = mock(PlayerDisconnectEvent.class);
            when(disconnect.getPlayer()).thenReturn(admin);
            runtime.chatControlPanel().onPlayerDisconnect(disconnect);
            assertEquals(0, runtime.panelSessionManager().activeCount());

            // TTL expiration purges abandoned session
            ProxiedPlayer admin2 = mockPlayer(UUID.randomUUID(), "Admin2", true);
            runtime.commandAdapter().execute(admin2, new String[]{"menu"});
            assertEquals(1, runtime.panelSessionManager().activeCount());
            now[0] = now[0].plus(Duration.ofMinutes(15));
            assertEquals(1, runtime.panelSessionManager().purgeExpired());
            assertEquals(0, runtime.panelSessionManager().activeCount());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void bungeeSchedulerHandlesConcurrentCompletionAndRacingShutdownAndStatusDetectsPort() throws Exception {
        ProxyServer proxy = mockBungeeProxy("BungeeCord", 25575, 4, 80);
        TaskScheduler taskScheduler = mock(TaskScheduler.class);
        when(proxy.getScheduler()).thenReturn(taskScheduler);
        Plugin plugin = mock(Plugin.class);

        BungeePlatformScheduler scheduler = new BungeePlatformScheduler(plugin, proxy, BlbxLogger.noop());

        // Task finishing concurrently before runAsync returns
        ScheduledTask concurrentHandle = mock(ScheduledTask.class);
        when(taskScheduler.runAsync(eq(plugin), any(Runnable.class))).thenAnswer(inv -> {
            Runnable r = inv.getArgument(1);
            CountDownLatch done = new CountDownLatch(1);
            new Thread(() -> {
                r.run();
                done.countDown();
            }).start();
            assertTrue(done.await(3, TimeUnit.SECONDS));
            return concurrentHandle;
        });
        scheduler.runProxyAsync(() -> {
        });
        verify(concurrentHandle, never()).cancel();

        // Racing close() cancels newly scheduled handle idempotently
        ScheduledTask racingHandle = mock(ScheduledTask.class);
        when(taskScheduler.runAsync(eq(plugin), any(Runnable.class))).thenAnswer(inv -> {
            scheduler.close();
            return racingHandle;
        });
        scheduler.runProxyAsync(() -> {
        });
        verify(racingHandle, times(1)).cancel();
        scheduler.close();
        verify(racingHandle, times(1)).cancel();

        // Status provider & MOTD resolver
        BungeeServerStatusProvider status = new BungeeServerStatusProvider(proxy);
        assertEquals(25575, status.detectedServerPort());
        assertEquals(4, status.placeholderContext().onlinePlayers());
        assertEquals(80, status.placeholderContext().maxPlayers());
        assertEquals("§eBungee §7(4/80)", new BungeeMotdPlaceholderResolver(new CorePlaceholderResolver()).resolve("&eBungee &7({online}/{max})", new PlaceholderContext(4, 80)));
        assertEquals("1.8.x-26.x", BungeeMotdPlaceholderResolver.versionRange("1.8.x, 1.9.x, 26.x"));
        assertEquals("1.8.x-26.x", BungeeMotdPlaceholderResolver.versionRange("1.8.x-26.x"));
    }

    @Test
    @SuppressWarnings("deprecation") // ProxyConfig is the only public BungeeCord 1.20 API exposing ListenerInfo
    void statusProviderAcceptsIpv6UnlessTheListenerIsBoundToOneAddress() {
        ProxyServer proxy = mockBungeeProxy("BungeeCord", 25577, 0, 20);
        BungeeServerStatusProvider status = new BungeeServerStatusProvider(proxy);
        assertTrue(status.acceptsIpv6());

        ListenerInfo listener = proxy.getConfig().getListeners().iterator().next();
        when(listener.getSocketAddress()).thenReturn(new InetSocketAddress("192.168.0.10", 25577));
        assertFalse(status.acceptsIpv6());
    }

    private static void flushScheduler(BungeePlatformScheduler scheduler) throws Exception {
        // Each step of a save (reconfigure, write, render) queues the next one on the same worker.
        for (int step = 0; step < 5; step++) {
            CountDownLatch barrier = new CountDownLatch(1);
            scheduler.runAsync(barrier::countDown);
            assertTrue(barrier.await(3, TimeUnit.SECONDS));
        }
    }

    private static ProxiedPlayer mockPlayer(UUID uuid, String name, boolean admin) {
        ProxiedPlayer player = mock(ProxiedPlayer.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getName()).thenReturn(name);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    @SuppressWarnings("deprecation") // ProxyConfig is the only public BungeeCord 1.20 API exposing ListenerInfo
    private static ProxyServer mockBungeeProxy(String name, int listenerPort, int online, int max) {
        ProxyServer proxy = mock(ProxyServer.class);
        ProxyConfig config = mock(ProxyConfig.class);
        ListenerInfo listener = mock(ListenerInfo.class);
        PluginManager pm = mock(PluginManager.class);
        TaskScheduler ts = mock(TaskScheduler.class);

        when(proxy.getName()).thenReturn(name);
        when(proxy.getVersion()).thenReturn("git:" + name + "-1.20-R0.2");
        when(proxy.getOnlineCount()).thenReturn(online);
        when(proxy.getConfig()).thenReturn(config);
        when(listener.getSocketAddress()).thenReturn(new InetSocketAddress("0.0.0.0", listenerPort));
        when(listener.getMaxPlayers()).thenReturn(max);
        when(config.getListeners()).thenReturn(List.of(listener));
        when(config.getPlayerLimit()).thenReturn(max);
        when(proxy.getPluginManager()).thenReturn(pm);
        when(proxy.getScheduler()).thenReturn(ts);
        when(ts.schedule(any(Plugin.class), any(Runnable.class), anyLong(), anyLong(), any(TimeUnit.class)))
                .thenReturn(mock(ScheduledTask.class));
        return proxy;
    }
}
