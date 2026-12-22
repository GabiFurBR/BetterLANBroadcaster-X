package com.betterlanbroadcasterx.core.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.diagnostics.LanProbe;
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
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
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

    private static final NetworkInterfaceDescriptor WIFI_OFF = new NetworkInterfaceDescriptor(
            "wlan0", "Wi-Fi", List.of(), false, false, true, false, false
    );
    private static final List<NetworkInterfaceDescriptor> INTERFACES = List.of(WIFI_OFF, DOCKER0, ETH0);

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

        assertEquals(14, harness.router.suggest(CommandContext.of(admin, "blbx")).size());
        assertEquals(List.of("start", "stop", "status"), harness.router.suggest(CommandContext.of(admin, "blbx", "st")));
        assertTrue(harness.router.suggest(CommandContext.of(admin, "blbx", "status", "extra")).isEmpty());

        assertEquals(List.of("pt-BR", "pt-PT"), harness.router.suggestLocales("pt"));

        harness.router.execute(CommandContext.of(admin, "blbx", "start")).join();
        List<String> nicSuggestions = harness.router.suggestKnownInterfaces("");
        assertTrue(nicSuggestions.contains("auto"));
        assertTrue(nicSuggestions.contains("eth0"));
        assertTrue(nicSuggestions.contains("192.168.1.50"));

        assertEquals(List.of("eth0"), harness.router.suggest(CommandContext.of(admin, "blb", "setinterface", "e")));
        assertEquals(List.of("auto"), harness.router.suggest(CommandContext.of(admin, "blb", "setport", "")));
        assertEquals(List.of("off"), harness.router.suggest(CommandContext.of(admin, "blb", "debug", "of")));
        assertEquals(List.of("all"), harness.router.suggest(CommandContext.of(admin, "blb", "interfaces", "")));
    }

    @Test
    @DisplayName("Help shows every subcommand with its arguments")
    void helpListsEverySubcommand() throws IOException {
        String help = run("help");
        for (SubcommandDefinition definition : BlbxCommandRouter.SUBCOMMANDS) {
            assertTrue(help.contains("/blb " + definition.usageSuffix()), definition.name());
        }
    }

    @Test
    @DisplayName("Settings can be changed from the console and are saved")
    void changesSettings() throws IOException {
        Harness harness = createHarness();

        assertSucceeds(harness, "setmotd", "&aMy", "server");
        assertEquals("&aMy server", harness.adminService.currentConfig().motd());
        assertSucceeds(harness, "setport", "25570");
        assertEquals(25570, harness.adminService.currentConfig().serverPort());
        assertSucceeds(harness, "setport", "auto");
        assertEquals(0, harness.adminService.currentConfig().serverPort());
        assertSucceeds(harness, "setdelay", "2000");
        assertEquals(2000L, harness.adminService.currentConfig().broadcastIntervalMs());
        assertSucceeds(harness, "setinterface", "ethernet");
        assertEquals("ethernet", harness.adminService.currentConfig().networkInterface());
        assertSucceeds(harness, "setinterface", "AUTO");
        assertEquals("auto", harness.adminService.currentConfig().networkInterface());
        assertSucceeds(harness, "debug", "on");
        assertTrue(harness.adminService.currentConfig().debug());
        assertTrue(assertSucceeds(harness, "debug").contains("Debug logging: Enabled"));
    }

    @Test
    @DisplayName("Invalid settings are explained and change nothing")
    void rejectsInvalidSettings() throws IOException {
        Harness harness = createHarness();
        BroadcastConfig before = harness.adminService.currentConfig();

        for (String command : List.of("setport abc", "setport 70000", "setdelay abc", "setdelay 10")) {
            CommandExecutionResult result = execute(harness, command.split(" "));
            assertEquals(CommandExecutionResult.Status.FAILURE, result.status(), command);
            assertEquals("config.invalid_value", result.messageKey(), command);
        }
        assertEquals("network.interface_not_found", execute(harness, "setinterface", "missing").messageKey());
        for (String command : List.of(
                "setmotd", "setport", "setdelay", "setinterface", "debug maybe", "debug on x", "interfaces some", "doctor x"
        )) {
            assertEquals(
                    CommandExecutionResult.Status.INVALID_USAGE, execute(harness, command.split(" ")).status(), command);
        }
        assertEquals(before, harness.adminService.currentConfig());
    }

    @Test
    @DisplayName("Interfaces in use come first and unusable ones are only counted")
    void hidesUnusableInterfaces() throws IOException {
        String visible = run("interfaces");
        assertTrue(visible.indexOf("eth0") < visible.indexOf("docker0"));
        assertFalse(visible.contains("wlan0"));
        assertTrue(visible.contains("1 unused interface(s) hidden. Use /blb interfaces all"));

        String all = run("interfaces", "all");
        assertTrue(all.indexOf("docker0") < all.indexOf("wlan0"));
        assertFalse(all.contains("hidden"));

        // A chosen interface that stopped working is exactly what someone would be looking for.
        Harness harness = createHarness();
        execute(harness, "start");
        execute(harness, "stop");
        assertSucceeds(harness, "setinterface", "wlan0");
        assertTrue(assertSucceeds(harness, "interfaces").contains("wlan0"));
    }

    @Test
    @DisplayName("Doctor shows each finding once, its solution, and a result")
    void showsDoctorReport() throws IOException {
        Harness harness = createHarness();
        execute(harness, "start");
        RecordingSender admin = admin();
        harness.router.execute(CommandContext.of(admin, "blb", "doctor")).join();
        String healthy = String.join("\n", admin.messages);
        assertEquals(2, healthy.split("Broadcast is running", -1).length);
        assertTrue(healthy.contains("The server accepts connections on port 25565"));
        assertTrue(healthy.contains("no problems found"));

        execute(harness, "stop");
        String stopped = assertSucceeds(harness, "doctor");
        assertTrue(stopped.contains("Run /blb start to enable broadcasting."));
        assertTrue(stopped.contains("1 problem(s) found"));
    }

    private String run(String... command) throws IOException {
        return assertSucceeds(createHarness(), command);
    }

    private static String assertSucceeds(Harness harness, String... command) {
        CommandExecutionResult result = execute(harness, command);
        assertEquals(CommandExecutionResult.Status.SUCCESS, result.status(), String.join(" ", command));
        return String.join("\n", result.renderedMessages());
    }

    /**
     * Runs a command and checks that the sender never sees a translation key instead of a text.
     */
    private static CommandExecutionResult execute(Harness harness, String... command) {
        RecordingSender admin = admin();
        CommandExecutionResult result = harness.router.execute(CommandContext.of(admin, "blb", command)).join();
        for (String line : admin.messages) {
            assertFalse(line.matches(".*(command|config|network|common)\\.[a-z]+[._][a-z_.]+.*"), line);
        }
        return result;
    }

    private static RecordingSender admin() {
        return new RecordingSender("Admin", true, true, true);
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
            public SendResult sendAll(byte[] payload, boolean ipv6) {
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
                () -> INTERFACES,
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
                () -> INTERFACES,
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                initial,
                "2.1.0",
                new HealthyNetwork()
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

    private static final class HealthyNetwork implements LanProbe {
        @Override
        public Capture listen(List<NetworkInterfaceDescriptor> interfaces, int advertisedPort, Duration duration) {
            return new Capture(Set.of("eth0"), Set.of(new InetSocketAddress("192.168.1.50", 40_000)));
        }

        @Override
        public Set<String> reachableHosts(Collection<String> hosts, int port, Duration timeout) {
            return Set.copyOf(hosts);
        }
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
