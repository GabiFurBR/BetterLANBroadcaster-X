package com.betterlanbroadcasterx.sponge;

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
import com.betterlanbroadcasterx.sponge.command.SpongeCommandAdapter;
import com.betterlanbroadcasterx.sponge.platform.SpongeMotdPlaceholderResolver;
import com.betterlanbroadcasterx.sponge.platform.SpongeServerStatusProvider;
import com.betterlanbroadcasterx.sponge.scheduler.SpongePlatformScheduler;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.spongepowered.api.Game;
import org.spongepowered.api.MinecraftVersion;
import org.spongepowered.api.Platform;
import org.spongepowered.api.Server;
import org.spongepowered.api.command.CommandCause;
import org.spongepowered.api.command.CommandCompletion;
import org.spongepowered.api.command.CommandResult;
import org.spongepowered.api.command.parameter.ArgumentReader;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;
import org.spongepowered.api.scheduler.ScheduledTask;
import org.spongepowered.api.scheduler.Scheduler;
import org.spongepowered.api.scheduler.Task;
import org.spongepowered.plugin.PluginContainer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpongeAdapterTest {

    private static final UpdateSource.Factory NO_UPDATES = (loader, minecraftVersion) -> UpdateSource.none();

    @TempDir
    Path tempDir;

    @Test
    void startupGeneratesDefaultConfigAndLangFilesAndShutsDownIdempotently() throws Exception {
        Game game = mockGame();
        Server server = mockServer(25569, 3, 40);
        PluginContainer container = mock(PluginContainer.class);
        MulticastTransport transport = mock(MulticastTransport.class);

        SpongePluginRuntime runtime = new SpongePluginRuntime(
                container,
                game,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.40"), true, false, true, false, false)),
                transport,
                Clock.systemUTC(),
                null,
                SpongeAdapterTest::mockTaskBuilder,
                NO_UPDATES
        );

        runtime.startup(server);
        assertTrue(runtime.isOperational());
        assertEquals(SupportedLocale.resolveConfigured("auto"), runtime.adminService().activeLocale());
        assertTrue(Files.isRegularFile(tempDir.resolve("config.yml")));
        assertTrue(Files.readString(tempDir.resolve("config.yml"), StandardCharsets.UTF_8).contains("language: auto"));
        assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("pt-BR.yml")));

        runtime.shutdown();
        runtime.shutdown();
        assertFalse(runtime.isOperational());
        verify(transport, times(1)).close();
    }

    @Test
    void malformedYamlRollsBackWithoutOverwritingUserFile() throws Exception {
        Path brokenDir = tempDir.resolve("broken");
        Files.createDirectories(brokenDir);
        String malformed = "broadcast-enabled: [broken";
        Files.writeString(brokenDir.resolve("config.yml"), malformed, StandardCharsets.UTF_8);

        MulticastTransport transport = mock(MulticastTransport.class);
        SpongePluginRuntime runtime = new SpongePluginRuntime(
                mock(PluginContainer.class),
                mockGame(),
                brokenDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                SpongeAdapterTest::mockTaskBuilder,
                NO_UPDATES
        );

        assertThrows(IOException.class, () -> runtime.startup(mockServer(25565, 0, 20)));
        assertFalse(runtime.isOperational());
        assertEquals(malformed, Files.readString(brokenDir.resolve("config.yml"), StandardCharsets.UTF_8));
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void multicastBroadcastsSpongeBoundPortAndResolvesPlaceholdersAndMiniMessage() throws Exception {
        Server server = mockServer(25581, 5, 30);
        Files.writeString(
                tempDir.resolve("config.yml"),
                """
                language: pt-BR
                broadcast-enabled: true
                broadcast-delay-ms: 60
                broadcast-port: 0
                network-interface: auto
                motd: "&aSponge LAN ({online}/{max})"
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

        SpongePluginRuntime runtime = new SpongePluginRuntime(
                mock(PluginContainer.class),
                mockGame(),
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.40"), true, false, true, false, false)),
                transport,
                Clock.systemUTC(),
                null,
                SpongeAdapterTest::mockTaskBuilder,
                NO_UPDATES
        );

        try {
            runtime.startup(server);
            assertTrue(sentLatch.await(3, TimeUnit.SECONDS));
            LanBroadcastPacket decoded = new LanPacketCodec().decode(payloads.get(0));
            assertEquals(25581, decoded.port());
            assertEquals("§aSponge LAN (5/30)", decoded.motd());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void commandsChatPanelPermissionsTtlDisconnectAndMotdWorkEndToEnd() throws Exception {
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

        SpongePluginRuntime runtime = new SpongePluginRuntime(
                mock(PluginContainer.class),
                mockGame(),
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.40"), true, false, true, false, false)),
                mock(MulticastTransport.class),
                clock,
                null,
                SpongeAdapterTest::mockTaskBuilder,
                NO_UPDATES
        );

        try {
            runtime.startup(mockServer(25565, 2, 20));
            CommandResult okResult = mock(CommandResult.class);
            SpongeCommandAdapter cmd = new SpongeCommandAdapter(
                    runtime.commandRouter(),
                    runtime.chatControlPanel(),
                    BlbxLogger.noop(),
                    () -> okResult,
                    text -> {
                        CommandCompletion completion = mock(CommandCompletion.class);
                        when(completion.completion()).thenReturn(text);
                        return completion;
                    }
            );

            // Unauthorized player denied and gets empty completions
            ServerPlayer guest = mockPlayer(UUID.randomUUID(), "Guest", false);
            CommandCause guestCause = mockPlayerCause(guest, false);
            cmd.process(guestCause, mockArgs("start"));
            assertTrue(cmd.complete(guestCause, mockArgs("")).isEmpty());

            // Console executes status & is denied menu cleanly
            Audience consoleAudience = mock(Audience.class);
            CommandCause consoleCause = mock(CommandCause.class);
            when(consoleCause.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
            when(consoleCause.first(ServerPlayer.class)).thenReturn(Optional.empty());
            when(consoleCause.audience()).thenReturn(consoleAudience);
            cmd.process(consoleCause, mockArgs("status"));
            cmd.process(consoleCause, mockArgs("menu"));
            assertEquals(0, runtime.panelSessionManager().activeCount());

            // Authorized player opens interactive Adventure chat panel & receives tab completions
            ServerPlayer admin = mockPlayer(UUID.randomUUID(), "SpongeAdmin", true);
            CommandCause adminCause = mockPlayerCause(admin, true);
            List<CommandCompletion> completions = cmd.complete(adminCause, mockArgs("st"));
            assertTrue(completions.stream().map(CommandCompletion::completion).anyMatch("status"::equals));

            cmd.process(adminCause, mockArgs("menu"));
            assertEquals(1, runtime.panelSessionManager().activeCount());
            ArgumentCaptor<Component> msgCaptor = ArgumentCaptor.forClass(Component.class);
            verify(admin, atLeastOnce()).sendMessage(msgCaptor.capture());
            assertTrue(msgCaptor.getAllValues().stream()
                    .anyMatch(c -> c.clickEvent() != null && c.clickEvent().action() == ClickEvent.Action.RUN_COMMAND));

            // Navigate to NETWORK_SETTINGS, stage eth0, confirm, save
            var active = runtime.panelSessionManager().getActiveSession(admin.uniqueId()).orElseThrow();
            int netIdx = active.indexedEntries().entrySet().stream()
                    .filter(e -> e.getValue().action().type() == MenuActionType.NAVIGATE
                            && e.getValue().action().targetSection() == MenuSection.NETWORK_SETTINGS)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow();
            cmd.process(adminCause, mockArgs("menu " + netIdx));
            flushScheduler(runtime.scheduler());
            active = runtime.panelSessionManager().getActiveSession(admin.uniqueId()).orElseThrow();
            assertEquals(MenuSection.NETWORK_SETTINGS, active.currentView().section());

            int eth0Idx = active.indexedEntries().entrySet().stream()
                    .filter(e -> e.getValue().action().type() == MenuActionType.STAGE_EDIT
                            && "eth0".equals(e.getValue().action().proposedValue()))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow();
            cmd.process(adminCause, mockArgs("menu " + eth0Idx));
            flushScheduler(runtime.scheduler());
            cmd.process(adminCause, mockArgs("menu confirm"));
            flushScheduler(runtime.scheduler());
            cmd.process(adminCause, mockArgs("menu save"));
            flushScheduler(runtime.scheduler());
            assertEquals("eth0", runtime.adminService().currentConfig().networkInterface());

            // MOTD edit via /blb menu motd <text>
            cmd.process(adminCause, mockArgs("menu motd Sponge Hub ({online}/{max})"));
            flushScheduler(runtime.scheduler());
            cmd.process(adminCause, mockArgs("menu save"));
            flushScheduler(runtime.scheduler());
            assertEquals("Sponge Hub ({online}/{max})", runtime.adminService().currentConfig().motd());

            // Disconnect cleanup & TTL purge
            runtime.onPlayerDisconnect(admin.uniqueId());
            assertEquals(0, runtime.panelSessionManager().activeCount());

            ServerPlayer admin2 = mockPlayer(UUID.randomUUID(), "Admin2", true);
            cmd.process(mockPlayerCause(admin2, true), mockArgs("menu"));
            now[0] = now[0].plus(Duration.ofMinutes(15));
            assertEquals(1, runtime.panelSessionManager().purgeExpired());
            assertEquals(0, runtime.panelSessionManager().activeCount());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void spongeSchedulerHandlesConcurrentCompletionAndRacingShutdownAndMotdResolverWorks() throws Exception {
        PluginContainer container = mock(PluginContainer.class);
        Scheduler asyncScheduler = mock(Scheduler.class);
        AtomicReference<Runnable> capturedTask = new AtomicReference<>();

        SpongePlatformScheduler scheduler = new SpongePlatformScheduler(
                container,
                asyncScheduler,
                () -> {
                    Task.Builder builder = mock(Task.Builder.class);
                    when(builder.plugin(any(PluginContainer.class))).thenReturn(builder);
                    when(builder.delay(any(Duration.class))).thenReturn(builder);
                    when(builder.interval(any(Duration.class))).thenReturn(builder);
                    when(builder.execute(any(Runnable.class))).thenAnswer(inv -> {
                        capturedTask.set(inv.getArgument(0));
                        return builder;
                    });
                    when(builder.build()).thenReturn(mock(Task.class));
                    return builder;
                },
                BlbxLogger.noop()
        );

        // Concurrent completion mid-registration
        ScheduledTask concurrentHandle = mock(ScheduledTask.class);
        when(asyncScheduler.submit(any(Task.class))).thenAnswer(inv -> {
            Runnable r = capturedTask.get();
            CountDownLatch done = new CountDownLatch(1);
            new Thread(() -> {
                r.run();
                done.countDown();
            }).start();
            assertTrue(done.await(3, TimeUnit.SECONDS));
            return concurrentHandle;
        });
        scheduler.runSpongeAsync(() -> {
        });
        verify(concurrentHandle, never()).cancel();

        // Racing close() cancels newly created ScheduledTask idempotently
        ScheduledTask racingHandle = mock(ScheduledTask.class);
        when(asyncScheduler.submit(any(Task.class))).thenAnswer(inv -> {
            scheduler.close();
            return racingHandle;
        });
        scheduler.runSpongeAsync(() -> {
        });
        verify(racingHandle, times(1)).cancel();
        scheduler.close();
        verify(racingHandle, times(1)).cancel();

        // Status provider & MOTD resolver
        SpongeServerStatusProvider status = new SpongeServerStatusProvider(1, 25, 25580);
        status.onPlayerJoin();
        assertEquals(2, status.placeholderContext().onlinePlayers());
        assertEquals(25580, status.detectedServerPort());

        SpongeMotdPlaceholderResolver resolver = new SpongeMotdPlaceholderResolver(new CorePlaceholderResolver(), BlbxLogger.noop());
        assertEquals("§aSponge §7(2/25)", resolver.resolve("&aSponge &7({online}/{max})", new PlaceholderContext(2, 25)));
        String mm = resolver.resolve("<green>Sponge</green> ({online}/{max})", new PlaceholderContext(2, 25));
        assertTrue(mm.contains("Sponge") && mm.contains("(2/25)") && mm.contains("§"));
    }

    @Test
    void statusProviderAcceptsIpv6UnlessServerIpIsSet() {
        assertTrue(acceptsIpv6("0.0.0.0"));
        // Sponge creates the address from the text of server-ip, and Java reads an empty text as localhost.
        assertTrue(acceptsIpv6(""));
        assertFalse(acceptsIpv6("192.168.0.10"));
    }

    private static boolean acceptsIpv6(String serverIp) {
        Server server = mockServer(25565, 0, 20);
        when(server.boundAddress()).thenReturn(Optional.of(new InetSocketAddress(serverIp, 25565)));
        return new SpongeServerStatusProvider(server).acceptsIpv6();
    }

    private static void flushScheduler(SpongePlatformScheduler scheduler) throws Exception {
        // Each step of a save (reconfigure, write, render) queues the next one on the same worker.
        for (int step = 0; step < 5; step++) {
            CountDownLatch barrier = new CountDownLatch(1);
            scheduler.runAsync(barrier::countDown);
            assertTrue(barrier.await(3, TimeUnit.SECONDS));
        }
    }

    private static Game mockGame() {
        Game game = mock(Game.class);
        Scheduler asyncScheduler = mock(Scheduler.class);
        Platform platform = mock(Platform.class);
        MinecraftVersion mcVersion = mock(MinecraftVersion.class);
        when(mcVersion.name()).thenReturn("1.19.4");
        when(platform.minecraftVersion()).thenReturn(mcVersion);
        when(game.platform()).thenReturn(platform);
        when(game.asyncScheduler()).thenReturn(asyncScheduler);
        when(asyncScheduler.submit(any(Task.class))).thenReturn(mock(ScheduledTask.class));
        return game;
    }

    private static Server mockServer(int boundPort, int online, int max) {
        Server server = mock(Server.class);
        when(server.onlinePlayers()).thenReturn(Collections.nCopies(online, mock(ServerPlayer.class)));
        when(server.maxPlayers()).thenReturn(max);
        when(server.boundAddress()).thenReturn(Optional.of(new InetSocketAddress("0.0.0.0", boundPort)));
        return server;
    }

    private static Task.Builder mockTaskBuilder() {
        Task.Builder builder = mock(Task.Builder.class);
        when(builder.plugin(any(PluginContainer.class))).thenReturn(builder);
        when(builder.delay(any(Duration.class))).thenReturn(builder);
        when(builder.interval(any(Duration.class))).thenReturn(builder);
        when(builder.execute(any(Runnable.class))).thenReturn(builder);
        when(builder.build()).thenReturn(mock(Task.class));
        return builder;
    }

    private static ServerPlayer mockPlayer(UUID uuid, String name, boolean admin) {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.uniqueId()).thenReturn(uuid);
        when(player.name()).thenReturn(name);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    private static CommandCause mockPlayerCause(ServerPlayer player, boolean admin) {
        CommandCause cause = mock(CommandCause.class);
        when(cause.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        when(cause.first(ServerPlayer.class)).thenReturn(Optional.of(player));
        when(cause.audience()).thenReturn(player);
        return cause;
    }

    private static ArgumentReader.Mutable mockArgs(String remaining) {
        ArgumentReader.Mutable reader = mock(ArgumentReader.Mutable.class);
        when(reader.remaining()).thenReturn(remaining);
        return reader;
    }
}
