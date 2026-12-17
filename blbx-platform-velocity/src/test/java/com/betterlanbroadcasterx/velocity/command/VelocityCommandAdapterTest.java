package com.betterlanbroadcasterx.velocity.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterLifecycle;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.velocity.panel.VelocityChatControlPanel;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.ConsoleCommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.util.ProxyVersion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VelocityCommandAdapterTest {

    private YamlTranslationService translations;
    private BlbxAdminService adminService;
    private TextControlPanelSessionManager sessionManager;
    private VelocityCommandAdapter adapter;

    @BeforeEach
    void setUp() {
        translations = new YamlTranslationService(null, false, BlbxLogger.noop());
        translations.reload();

        BroadcasterLifecycle lifecycle = new BroadcasterLifecycle() {
            private volatile BroadcasterState state = BroadcasterState.STOPPED;

            @Override
            public CompletableFuture<Void> start(BroadcastConfig config) {
                state = BroadcasterState.RUNNING;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> startWithRetry(BroadcastConfig config) {
                return start(config);
            }

            @Override
            public CompletableFuture<Void> reconfigure(BroadcastConfig config) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> stop() {
                state = BroadcasterState.STOPPED;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> shutdown() {
                state = BroadcasterState.STOPPED;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public BroadcasterState state() {
                return state;
            }

            @Override
            public BroadcasterStatus status() {
                return new BroadcasterStatus(state, 25577, List.of(), 0L, 0L, 0L, 0L, null);
            }
        };

        ConfigStore inMemoryStore = new ConfigStore() {
            private volatile BroadcastConfig config = BroadcastConfig.defaults().toBuilder().language("pt-BR").build();

            @Override
            public BroadcastConfig load() {
                return config;
            }

            @Override
            public BroadcastConfig reload() {
                return config;
            }

            @Override
            public void save(BroadcastConfig next) {
                config = next;
            }

            @Override
            public CompletableFuture<Void> saveAsync(BroadcastConfig next) {
                config = next;
                return CompletableFuture.completedFuture(null);
            }
        };

        adminService = new DefaultBlbxAdminService(
                lifecycle,
                inMemoryStore,
                () -> List.of(
                        new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.5"), true, false, true, false, false)
                ),
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                BroadcastConfig.defaults().toBuilder().language("pt-BR").build(),
                "2.1.0"
        );

        ProxyServer proxy = mock(ProxyServer.class);
        when(proxy.getVersion()).thenReturn(new ProxyVersion("Velocity", "PaperMC", "3.4.0"));

        ControlPanelController controller = new ControlPanelController(adminService, translations);
        sessionManager = new TextControlPanelSessionManager();
        VelocityChatControlPanel chatPanel = new VelocityChatControlPanel(
                proxy,
                controller,
                sessionManager,
                translations,
                BlbxLogger.noop()
        );
        BlbxCommandRouter router = new BlbxCommandRouter(adminService, translations, controller, chatPanel);
        adapter = new VelocityCommandAdapter(router, chatPanel, BlbxLogger.noop());
    }

    @Test
    void noArgumentsAndAllAliasesDisplayHelp() {
        for (String alias : List.of("blb", "blbx", "betterlanbroadcaster")) {
            Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
            adapter.execute(invocation(player, alias));

            List<String> lines = capturedMessages(player);
            assertFalse(lines.isEmpty());
            assertTrue(lines.stream().anyMatch(line -> line.contains("/" + alias + " help")
                    || line.contains("BetterLANBroadcasterX")));
        }
    }

    @Test
    void executesAllStandardAdministrativeSubcommandsFromConsoleAndPlayer() {
        ConsoleCommandSource console = mock(ConsoleCommandSource.class);
        when(console.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);

        adapter.execute(invocation(console, "blb", "help"));
        adapter.execute(invocation(console, "blb", "start"));
        assertTrue(adminService.broadcasterStatus().isRunning());
        adapter.execute(invocation(console, "blb", "status"));
        adapter.execute(invocation(console, "blb", "info"));
        adapter.execute(invocation(console, "blb", "interfaces"));
        adapter.execute(invocation(console, "blb", "reload"));
        adapter.execute(invocation(console, "blb", "stop"));
        assertFalse(adminService.broadcasterStatus().isRunning());

        // Console /blb menu returns unsupported cleanly
        ConsoleCommandSource consoleMenu = mock(ConsoleCommandSource.class);
        when(consoleMenu.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
        adapter.execute(invocation(consoleMenu, "blb", "menu"));
        List<String> menuMsgs = capturedMessages(consoleMenu);
        assertTrue(menuMsgs.get(0).contains(translations.translate("command.menu.unsupported", Map.of("label", "blb"))));
    }

    @Test
    void deniesUnauthorizedExecutionAndTabCompletionAndHandlesInvalidArguments() {
        Player unauthorized = mockPlayer(UUID.randomUUID(), "Guest", false);
        adapter.execute(invocation(unauthorized, "blb", "start"));
        assertFalse(adminService.broadcasterStatus().isRunning());
        List<String> denied = capturedMessages(unauthorized);
        assertEquals(1, denied.size());
        assertTrue(denied.get(0).contains(translations.translate("command.permission_denied")));

        assertTrue(adapter.suggest(invocation(unauthorized, "blb", "")).isEmpty());

        // Authorized tab-completion & unknown subcommand
        Player admin = mockPlayer(UUID.randomUUID(), "Admin", true);
        List<String> suggestions = adapter.suggest(invocation(admin, "blb", "st"));
        assertTrue(suggestions.contains("start"));
        assertTrue(suggestions.contains("stop"));
        assertTrue(suggestions.contains("status"));

        adapter.execute(invocation(admin, "blb", "unknowncmd"));
        List<String> unknownMsgs = capturedMessages(admin);
        assertTrue(unknownMsgs.stream().anyMatch(m -> m.contains("unknowncmd") && m.contains("/blb help")));
    }

    @Test
    void authorizedPlayerOpensChatMenuAndReceivesMenuTabSuggestions() {
        Player admin = mockPlayer(UUID.randomUUID(), "Admin", true);
        adapter.execute(invocation(admin, "blbx", "menu"));
        assertEquals(1, sessionManager.activeCount());

        List<String> panelSuggestions = adapter.suggest(invocation(admin, "blbx", "menu", "c"));
        assertTrue(panelSuggestions.contains("confirm"));
        assertTrue(panelSuggestions.contains("cancel"));
        assertTrue(panelSuggestions.contains("close"));
    }

    private static Player mockPlayer(UUID uuid, String name, boolean admin) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getUsername()).thenReturn(name);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    private static SimpleCommand.Invocation invocation(CommandSource source, String alias, String... args) {
        SimpleCommand.Invocation inv = mock(SimpleCommand.Invocation.class);
        when(inv.source()).thenReturn(source);
        when(inv.alias()).thenReturn(alias);
        when(inv.arguments()).thenReturn(args);
        return inv;
    }

    private static List<String> capturedMessages(CommandSource source) {
        ArgumentCaptor<Component> captor = ArgumentCaptor.forClass(Component.class);
        verify(source, atLeastOnce()).sendMessage(captor.capture());
        return captor.getAllValues().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .toList();
    }
}
