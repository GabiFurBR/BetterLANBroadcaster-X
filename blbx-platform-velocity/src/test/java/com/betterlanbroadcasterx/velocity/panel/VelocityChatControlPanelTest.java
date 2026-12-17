package com.betterlanbroadcasterx.velocity.panel;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterLifecycle;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuActionType;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.velocity.command.VelocityCommandSender;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.util.ProxyVersion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VelocityChatControlPanelTest {

    private MutableClock clock;
    private YamlTranslationService translations;
    private BlbxAdminService adminService;
    private ControlPanelController controller;
    private TextControlPanelSessionManager sessionManager;
    private VelocityChatControlPanel chatPanel;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T12:00:00Z"));
        translations = new YamlTranslationService(null, false, BlbxLogger.noop());
        translations.reload();

        BroadcasterLifecycle lifecycle = new BroadcasterLifecycle() {
            private volatile BroadcasterState state = BroadcasterState.RUNNING;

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
                return new BroadcasterStatus(state, 25577, List.of(), 2L, 10L, 0L, 5000L, null);
            }
        };

        ConfigStore store = new ConfigStore() {
            private volatile BroadcastConfig current = BroadcastConfig.defaults().toBuilder().language("pt-BR").build();

            @Override
            public BroadcastConfig load() {
                return current;
            }

            @Override
            public BroadcastConfig reload() {
                return current;
            }

            @Override
            public void save(BroadcastConfig config) {
                current = config;
            }

            @Override
            public CompletableFuture<Void> saveAsync(BroadcastConfig config) {
                current = config;
                return CompletableFuture.completedFuture(null);
            }
        };

        adminService = new DefaultBlbxAdminService(
                lifecycle,
                store,
                () -> List.of(
                        new NetworkInterfaceDescriptor("eth0", "Ethernet 0", List.of("192.168.1.10"), true, false, true, false, false),
                        new NetworkInterfaceDescriptor("wlan0", "Wi-Fi", List.of("192.168.1.20"), true, false, true, false, false)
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

        controller = new ControlPanelController(adminService, translations);
        sessionManager = new TextControlPanelSessionManager(clock, Duration.ofMinutes(5), Duration.ofSeconds(30));
        chatPanel = new VelocityChatControlPanel(proxy, controller, sessionManager, translations, BlbxLogger.noop());
    }

    @Test
    void rendersInteractiveClickButtonsAndPlainTextFallbackAndNavigatesAllEightSections() {
        Player player = mockPlayer(UUID.randomUUID(), "ProxyAdmin", true);
        openPanelFor(player);

        ArgumentCaptor<Component> captor = ArgumentCaptor.forClass(Component.class);
        verify(player, atLeastOnce()).sendMessage(captor.capture());
        List<Component> sent = captor.getAllValues();

        // Must emit interactive ClickEvent buttons AND plain-text numbered fallback footer
        assertTrue(sent.stream().anyMatch(c -> c.clickEvent() != null
                && c.clickEvent().action() == ClickEvent.Action.RUN_COMMAND));
        assertTrue(sent.stream()
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .anyMatch(line -> line.contains("Use /blb menu <number>")));

        List<MenuSection> sections = List.of(
                MenuSection.BROADCASTING,
                MenuSection.GENERAL_SETTINGS,
                MenuSection.NETWORK_SETTINGS,
                MenuSection.MOTD_SETTINGS,
                MenuSection.LANGUAGE_SETTINGS,
                MenuSection.DIAGNOSTICS,
                MenuSection.INFORMATION
        );

        for (MenuSection target : sections) {
            TextControlPanelSessionManager.ActivePanelSession active =
                    sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();
            assertEquals(MenuSection.MAIN_DASHBOARD, active.currentView().section());

            int idx = findIndex(active, MenuActionType.NAVIGATE, target);
            chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(idx)});

            active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();
            assertEquals(target, active.currentView().section());

            if (target == MenuSection.INFORMATION) {
                ArgumentCaptor<Component> infoCaptor = ArgumentCaptor.forClass(Component.class);
                verify(player, atLeastOnce()).sendMessage(infoCaptor.capture());
                List<String> allLines = infoCaptor.getAllValues().stream()
                        .map(PlainTextComponentSerializer.plainText()::serialize)
                        .toList();
                assertTrue(allLines.stream().anyMatch(l -> l.contains("Platform: Velocity")));
                assertTrue(allLines.stream().anyMatch(l -> l.contains("Java: ")));
            }

            chatPanel.handleMenuCommand(player, "blb", new String[]{"back"});
            active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();
            assertEquals(MenuSection.MAIN_DASHBOARD, active.currentView().section());
        }
    }

    @Test
    void enforcesIndependentSessionsTtlExpirationDisconnectCleanupAndPermissionRevocation() {
        Player playerA = mockPlayer(UUID.randomUUID(), "AdminA", true);
        Player playerB = mockPlayer(UUID.randomUUID(), "AdminB", true);

        openPanelFor(playerA);
        openPanelFor(playerB);
        assertEquals(2, sessionManager.activeCount());

        UUID tokenA = sessionManager.getActiveSession(playerA.getUniqueId()).orElseThrow().sessionToken();
        UUID tokenB = sessionManager.getActiveSession(playerB.getUniqueId()).orElseThrow().sessionToken();
        assertNotEquals(tokenA, tokenB);

        // Disconnect removes only playerA
        DisconnectEvent disconnect = mock(DisconnectEvent.class);
        when(disconnect.getPlayer()).thenReturn(playerA);
        chatPanel.onPlayerDisconnect(disconnect);
        assertEquals(1, sessionManager.activeCount());
        assertTrue(sessionManager.getActiveSession(playerA.getUniqueId()).isEmpty());

        // Revoking permission on playerB blocks actions
        when(playerB.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(false);
        chatPanel.handleMenuCommand(playerB, "blb", new String[]{"1"});
        assertEquals(MenuSection.MAIN_DASHBOARD,
                sessionManager.getActiveSession(playerB.getUniqueId()).orElseThrow().currentView().section());

        // Re-grant permission, advance past TTL -> session expires cleanly
        when(playerB.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
        clock.advance(Duration.ofMinutes(6));
        assertEquals(1, sessionManager.purgeExpired());
        assertEquals(0, sessionManager.activeCount());
    }

    @Test
    void networkCriticalEditRequiresConfirmationSupportsCancellationAndSavesAfterConfirm() {
        Player player = mockPlayer(UUID.randomUUID(), "ProxyAdmin", true);
        openPanelFor(player);
        TextControlPanelSessionManager.ActivePanelSession active =
                sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();

        int netIdx = findIndex(active, MenuActionType.NAVIGATE, MenuSection.NETWORK_SETTINGS);
        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(netIdx)});
        active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();

        int eth0Idx = active.indexedEntries().entrySet().stream()
                .filter(e -> e.getValue().action().type() == MenuActionType.STAGE_EDIT
                        && "network-interface".equals(e.getValue().action().settingKey())
                        && "eth0".equals(e.getValue().action().proposedValue()))
                .findFirst()
                .orElseThrow()
                .getKey();

        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(eth0Idx)});
        assertTrue(active.coreSession().pendingEdit().isPresent());
        assertTrue(active.coreSession().pendingEdit().get().requiresConfirmation());

        // Cancel leaves config untouched
        chatPanel.handleMenuCommand(player, "blb", new String[]{"cancel"});
        assertTrue(active.coreSession().pendingEdit().isEmpty());
        assertEquals("auto", adminService.currentConfig().networkInterface());

        // Stage -> confirm -> save applies change
        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(eth0Idx)});
        chatPanel.handleMenuCommand(player, "blb", new String[]{"confirm"});
        chatPanel.handleMenuCommand(player, "blb", new String[]{"save"});
        assertEquals("eth0", adminService.currentConfig().networkInterface());
    }

    @Test
    void motdEditingValidatesRejectsInvalidAllowsCancelAndAppliesValidAndLanguageSwitchWorks() {
        Player player = mockPlayer(UUID.randomUUID(), "ProxyAdmin", true);
        openPanelFor(player);
        TextControlPanelSessionManager.ActivePanelSession active =
                sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();

        // Navigate to MOTD_SETTINGS
        int motdNavIdx = findIndex(active, MenuActionType.NAVIGATE, MenuSection.MOTD_SETTINGS);
        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(motdNavIdx)});
        active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();

        // Invalid MOTD rejected
        chatPanel.handleMenuCommand(player, "blb", new String[]{"motd", "[MOTD][/MOTD]"});
        assertTrue(active.coreSession().pendingEdit().isEmpty());

        // Valid MOTD staged and saved
        chatPanel.handleMenuCommand(player, "blb", new String[]{"motd", "Velocity", "LAN", "({online}/{max})"});
        assertTrue(active.coreSession().pendingEdit().isPresent());
        chatPanel.handleMenuCommand(player, "blb", new String[]{"save"});
        assertEquals("Velocity LAN ({online}/{max})", adminService.currentConfig().motd());

        // Navigate back -> Language Settings -> switch to en-US
        chatPanel.handleMenuCommand(player, "blb", new String[]{"back"});
        active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();
        int langNavIdx = findIndex(active, MenuActionType.NAVIGATE, MenuSection.LANGUAGE_SETTINGS);
        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(langNavIdx)});
        active = sessionManager.getActiveSession(player.getUniqueId()).orElseThrow();

        int enIdx = active.indexedEntries().entrySet().stream()
                .filter(e -> e.getValue().action().type() == MenuActionType.STAGE_EDIT
                        && "language".equals(e.getValue().action().settingKey())
                        && "en-US".equals(e.getValue().action().proposedValue()))
                .findFirst()
                .orElseThrow()
                .getKey();
        chatPanel.handleMenuCommand(player, "blb", new String[]{Integer.toString(enIdx)});
        chatPanel.handleMenuCommand(player, "blb", new String[]{"save"});
        assertEquals(SupportedLocale.EN_US, adminService.activeLocale());

        // Close cleans up session
        chatPanel.handleMenuCommand(player, "blb", new String[]{"close"});
        assertEquals(0, sessionManager.activeCount());
    }

    private void openPanelFor(Player player) {
        ControlPanelSession coreSession = new ControlPanelSession(player.getUsername());
        MenuView initial = controller.open(player::hasPermission, coreSession).join().updatedView();
        chatPanel.open(new VelocityCommandSender(player), coreSession, initial);
    }

    private static int findIndex(
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuActionType actionType,
            MenuSection targetSection
    ) {
        return active.indexedEntries().entrySet().stream()
                .filter(e -> e.getValue().action().type() == actionType
                        && e.getValue().action().targetSection() == targetSection)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No entry found for " + actionType + " -> " + targetSection));
    }

    private static Player mockPlayer(UUID uuid, String name, boolean admin) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getUsername()).thenReturn(name);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant initial) {
            this.instant = initial;
        }

        void advance(Duration delta) {
            this.instant = this.instant.plus(delta);
        }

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
            return instant;
        }
    }
}
