package com.betterlanbroadcasterx.core.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlbxCommandRouterTest {

    private static final NetworkInterfaceDescriptor ETH0 = new NetworkInterfaceDescriptor(
            "eth0", "Ethernet", List.of("192.168.1.50"), true, false, true, false, false
    );
    private static final NetworkInterfaceDescriptor DOCKER0 = new NetworkInterfaceDescriptor(
            "docker0", "Docker Bridge", List.of("172.17.0.1"), true, false, true, true, false
    );

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Recognizes approved command roots and denies unauthorized execution and tab completion")
    void validatesRootAliasesAndPermissions() throws IOException {
        assertTrue(BlbxCommandRouter.isSupportedRoot("blb"));
        assertTrue(BlbxCommandRouter.isSupportedRoot("/blbx"));
        assertTrue(BlbxCommandRouter.isSupportedRoot("BetterLANBroadcaster"));
        assertFalse(BlbxCommandRouter.isSupportedRoot("other"));

        Harness harness = createHarness();
        RecordingSender guest = new RecordingSender("Guest", true, false, true);

        CommandExecutionResult denied = harness.router.execute(CommandContext.of(guest, "blbx", "status")).join();
        assertEquals(CommandExecutionResult.Status.PERMISSION_DENIED, denied.status());
        assertEquals("command.permission_denied", denied.messageKey());
        assertFalse(guest.messages.isEmpty());
        assertTrue(harness.router.suggest(CommandContext.of(guest, "blbx")).isEmpty());
    }

    @Test
    @DisplayName("Displays help on empty args and handles invalid usage and unknown subcommands")
    void handlesHelpAndInvalidArguments() throws IOException {
        Harness harness = createHarness();
        RecordingSender admin = new RecordingSender("Admin", true, true, true);

        CommandExecutionResult rootHelp = harness.router.execute(CommandContext.of(admin, "blbx")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, rootHelp.status());
        assertEquals("command.help.title", rootHelp.messageKey());
        assertTrue(rootHelp.renderedMessages().size() >= 10);

        CommandExecutionResult unknown = harness.router.execute(CommandContext.of(admin, "blbx", "foobar")).join();
        assertEquals(CommandExecutionResult.Status.INVALID_USAGE, unknown.status());
        assertEquals("command.unknown_subcommand", unknown.messageKey());

        CommandExecutionResult extraArg = harness.router.execute(CommandContext.of(admin, "blbx", "start", "extra")).join();
        assertEquals(CommandExecutionResult.Status.INVALID_USAGE, extraArg.status());
        assertEquals("command.invalid_usage", extraArg.messageKey());
    }

    @Test
    @DisplayName("Executes start, status, info, interfaces, reload, stop, and menu commands through shared admin service")
    void executesAllAdministrativeCommands() throws IOException {
        Harness harness = createHarness();
        RecordingSender playerAdmin = new RecordingSender("AdminPlayer", true, true, true);
        RecordingSender velocityPlayer = new RecordingSender("ProxyPlayer", true, true, false);
        RecordingSender console = new RecordingSender("CONSOLE", false, true, false);

        // Start
        CommandExecutionResult start = harness.router.execute(CommandContext.of(playerAdmin, "blb", "start")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, start.status());
        assertTrue(harness.adminService.currentConfig().broadcastEnabled());

        // Status
        CommandExecutionResult status = harness.router.execute(CommandContext.of(playerAdmin, "blb", "status")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, status.status());
        assertTrue(status.renderedMessages().stream().anyMatch(line -> line.contains("RUNNING")));
        assertTrue(status.renderedMessages().stream().anyMatch(line -> line.contains("224.0.2.60:4445")));

        // Info
        CommandExecutionResult info = harness.router.execute(CommandContext.of(playerAdmin, "blb", "info")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, info.status());
        assertTrue(info.renderedMessages().stream().anyMatch(line -> line.contains(BlbxIdentity.NAME)));
        assertTrue(info.renderedMessages().stream().anyMatch(line -> line.contains(BlbxIdentity.SLOGAN)));

        // Interfaces
        CommandExecutionResult interfaces = harness.router.execute(CommandContext.of(playerAdmin, "blb", "interfaces")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, interfaces.status());
        assertTrue(interfaces.renderedMessages().stream().anyMatch(line -> line.contains("eth0")));
        assertTrue(interfaces.renderedMessages().stream().anyMatch(line -> line.contains("docker0")));

        // Reload
        CommandExecutionResult reload = harness.router.execute(CommandContext.of(playerAdmin, "blb", "reload")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, reload.status());

        // Menu supported on player with GUI support
        CommandExecutionResult menuOk = harness.router.execute(CommandContext.of(playerAdmin, "blbx", "menu")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, menuOk.status());
        assertNotNull(harness.lastOpenedView.get());
        assertEquals(MenuSection.MAIN_DASHBOARD, harness.lastOpenedView.get().section());

        // Menu unsupported on Velocity player and console
        assertEquals(CommandExecutionResult.Status.UNSUPPORTED,
                harness.router.execute(CommandContext.of(velocityPlayer, "blbx", "menu")).join().status());
        assertEquals(CommandExecutionResult.Status.UNSUPPORTED,
                harness.router.execute(CommandContext.of(console, "blbx", "menu")).join().status());

        // Stop
        CommandExecutionResult stop = harness.router.execute(CommandContext.of(playerAdmin, "blb", "stop")).join();
        assertEquals(CommandExecutionResult.Status.SUCCESS, stop.status());
        assertFalse(harness.adminService.currentConfig().broadcastEnabled());
    }

    @Test
    @DisplayName("Provides accurate tab-completion for subcommands, locales, and cached interfaces")
    void providesTabCompletionSuggestions() throws IOException {
        Harness harness = createHarness();
        RecordingSender admin = new RecordingSender("Admin", true, true, true);

        assertEquals(8, harness.router.suggest(CommandContext.of(admin, "blbx")).size());
        assertEquals(List.of("start", "stop", "status"), harness.router.suggest(CommandContext.of(admin, "blbx", "st")));
        assertTrue(harness.router.suggest(CommandContext.of(admin, "blbx", "status", "extra")).isEmpty());

        assertEquals(List.of("pt-BR", "pt-PT"), harness.router.suggestLocales("pt"));

        harness.router.execute(CommandContext.of(admin, "blbx", "start")).join();
        List<String> nicSuggestions = harness.router.suggestKnownInterfaces("");
        assertTrue(nicSuggestions.contains("auto"));
        assertTrue(nicSuggestions.contains("eth0"));
        assertTrue(nicSuggestions.contains("192.168.1.50"));
    }

    private Harness createHarness() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        BroadcastConfig initial = BroadcastConfig.builder()
                .language(SupportedLocale.EN_US.code())
                .networkInterfaceExcludes(List.of("docker0"))
                .build();
        YamlConfigStore store = new YamlConfigStore(configFile, Runnable::run);
        store.save(initial);

        YamlTranslationService translations = new YamlTranslationService();
        MulticastTransport transport = new MulticastTransport() {
            private volatile List<NetworkInterfaceDescriptor> active = List.of();

            @Override
            public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) {
                active = List.copyOf(interfaces);
            }

            @Override
            public SendResult sendAll(byte[] payload) {
                return new SendResult(active.size(), 0);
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

        BlbxScheduler scheduler = new BlbxScheduler() {
            @Override
            public void runAsync(Runnable task) {
                task.run();
            }

            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                return new ScheduledTaskHandle() {
                    private boolean cancelled;

                    @Override
                    public void cancel() {
                        cancelled = true;
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelled;
                    }
                };
            }

            @Override
            public void close() {
            }
        };

        LanBroadcastEngine engine = new LanBroadcastEngine(
                new LanPacketCodec(),
                () -> List.of(ETH0, DOCKER0),
                new NetworkInterfaceSelector(),
                transport,
                new ServerStatusProvider() {
                    @Override
                    public PlaceholderContext placeholderContext() {
                        return new PlaceholderContext(5, 50);
                    }

                    @Override
                    public int detectedServerPort() {
                        return 25565;
                    }
                },
                new CorePlaceholderResolver(),
                scheduler,
                false,
                BlbxLogger.noop(),
                System::nanoTime,
                System::currentTimeMillis,
                TimeUnit.SECONDS.toNanos(5),
                TimeUnit.SECONDS.toNanos(10),
                TimeUnit.SECONDS.toNanos(5)
        );

        DefaultBlbxAdminService adminService = new DefaultBlbxAdminService(
                engine,
                store,
                () -> List.of(ETH0, DOCKER0),
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                initial,
                "0.1.0-SNAPSHOT"
        );

        ControlPanelController panelController = new ControlPanelController(adminService, translations);
        AtomicReference<MenuView> openedView = new AtomicReference<>();
        BlbxCommandRouter router = new BlbxCommandRouter(
                adminService,
                translations,
                panelController,
                (sender, session, view) -> openedView.set(view)
        );

        return new Harness(adminService, router, openedView);
    }

    private record Harness(
            DefaultBlbxAdminService adminService,
            BlbxCommandRouter router,
            AtomicReference<MenuView> lastOpenedView
    ) {
    }

    private static final class RecordingSender implements CommandSender {
        private final String name;
        private final boolean player;
        private final boolean admin;
        private final boolean guiSupported;
        final List<String> messages = new ArrayList<>();

        private RecordingSender(String name, boolean player, boolean admin, boolean guiSupported) {
            this.name = name;
            this.player = player;
            this.admin = admin;
            this.guiSupported = guiSupported;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean isPlayer() {
            return player;
        }

        @Override
        public boolean supportsGraphicalMenu() {
            return guiSupported;
        }

        @Override
        public boolean hasPermission(String permission) {
            return admin;
        }

        @Override
        public void sendMessage(String message) {
            messages.add(message);
        }
    }
}
