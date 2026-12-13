package com.betterlanbroadcasterx.paper.gui;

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
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.paper.command.PaperCommandSender;
import com.betterlanbroadcasterx.paper.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.DragType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaperGuiManagerTest {

    private MutableClock clock;
    private YamlTranslationService translations;
    private BlbxAdminService adminService;
    private ControlPanelController controller;
    private PaperGuiSessionManager sessionManager;
    private PaperGuiManager guiManager;
    private Server server;
    private PaperPlatformScheduler scheduler;
    private List<List<String>> renderedLores;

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
            public CompletableFuture<Void> stop() {
                state = BroadcasterState.STOPPED;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> reconfigure(BroadcastConfig newConfig) {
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
                return new BroadcasterStatus(state, 25565, List.of(), 1L, 5L, 0L, 1_000L, null);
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
                        new NetworkInterfaceDescriptor("wlan0", "Wi-Fi", List.of("192.168.1.25"), true, false, true, false, false)
                ),
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                BroadcastConfig.defaults().toBuilder().language("pt-BR").build(),
                "0.1.0-SNAPSHOT"
        );

        controller = new ControlPanelController(adminService, translations);
        sessionManager = new PaperGuiSessionManager(clock, Duration.ofMinutes(5), Duration.ofSeconds(30));
        scheduler = new ImmediateScheduler();

        server = mock(Server.class);
        when(server.getName()).thenReturn("Paper");
        when(server.getVersion()).thenReturn("git-Paper-497 (MC: 1.20.4)");
        when(server.createInventory(any(InventoryHolder.class), anyInt(), any(Component.class))).thenAnswer(invocation -> {
            InventoryHolder holder = invocation.getArgument(0);
            int size = invocation.getArgument(1);
            Inventory inventory = mock(Inventory.class);
            when(inventory.getHolder()).thenReturn(holder);
            when(inventory.getSize()).thenReturn(size);
            return inventory;
        });

        renderedLores = new ArrayList<>();
        PaperMenuRenderer renderer = new PaperMenuRenderer(
                server,
                ServerRuntimeFlavor.PAPER,
                (material, title, loreLines, highlighted, palette) -> {
                    renderedLores.add(loreLines);
                    return mock(ItemStack.class);
                }
        );

        guiManager = new PaperGuiManager(
                controller,
                renderer,
                sessionManager,
                scheduler,
                translations,
                BlbxLogger.noop()
        );
    }

    @Test
    void opensFiftyFourSlotDashboardAndNavigatesAcrossAllEightSections() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        Inventory topInventory = openDashboardFor(player);
        assertEquals(MenuView.DEFAULT_CHEST_SIZE, topInventory.getSize());
        BlbxInventoryHolder initialHolder = assertInstanceOf(BlbxInventoryHolder.class, topInventory.getHolder());
        assertEquals(MenuSection.MAIN_DASHBOARD, initialHolder.section());

        // Navigate from Main Dashboard to each of the 7 sub-sections and back
        List<MenuSection> subSections = List.of(
                MenuSection.BROADCASTING,
                MenuSection.GENERAL_SETTINGS,
                MenuSection.NETWORK_SETTINGS,
                MenuSection.MOTD_SETTINGS,
                MenuSection.LANGUAGE_SETTINGS,
                MenuSection.DIAGNOSTICS,
                MenuSection.INFORMATION
        );

        for (MenuSection target : subSections) {
            PaperGuiSessionManager.ActiveGuiSession active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
            assertEquals(MenuSection.MAIN_DASHBOARD, active.currentView().section());

            int navSlot = findSlot(active.currentView(), MenuActionType.NAVIGATE, target);
            clickSlot(player, topInventoryFor(active), navSlot, ClickType.LEFT);

            active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
            assertEquals(target, active.currentView().section());

            if (target == MenuSection.INFORMATION) {
                assertTrue(renderedLores.stream().flatMap(List::stream)
                        .anyMatch(line -> line.contains("Platform: Paper")));
                assertTrue(renderedLores.stream().flatMap(List::stream)
                        .anyMatch(line -> line.contains("Java: ")));
            }

            clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_BACK, ClickType.LEFT);
            active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
            assertEquals(MenuSection.MAIN_DASHBOARD, active.currentView().section());
        }
    }

    @Test
    void blocksAllInventoryManipulationAndDoesNotBlockOrdinaryInventories() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        Inventory blbxInventory = openDashboardFor(player);
        Inventory bottomInventory = mock(Inventory.class);

        for (ClickType clickType : List.of(
                ClickType.SHIFT_LEFT,
                ClickType.SHIFT_RIGHT,
                ClickType.DOUBLE_CLICK,
                ClickType.NUMBER_KEY,
                ClickType.SWAP_OFFHAND,
                ClickType.DROP,
                ClickType.CONTROL_DROP,
                ClickType.MIDDLE
        )) {
            InventoryClickEvent event = mockClickEvent(player, blbxInventory, blbxInventory, 0, clickType);
            guiManager.onInventoryClick(event);
            verify(event).setCancelled(true);
        }

        // Bottom inventory click must also be cancelled while BLBX GUI is open
        InventoryClickEvent bottomClick = mockClickEvent(player, blbxInventory, bottomInventory, 5, ClickType.LEFT);
        guiManager.onInventoryClick(bottomClick);
        verify(bottomClick).setCancelled(true);

        // Drag across BLBX inventory must be cancelled
        InventoryDragEvent dragEvent = mock(InventoryDragEvent.class);
        InventoryView dragView = mock(InventoryView.class);
        when(dragView.getTopInventory()).thenReturn(blbxInventory);
        when(dragEvent.getView()).thenReturn(dragView);
        when(dragEvent.getType()).thenReturn(DragType.EVEN);
        when(dragEvent.getNewItems()).thenReturn(Map.of());
        guiManager.onInventoryDrag(dragEvent);
        verify(dragEvent).setCancelled(true);

        // Ordinary non-BLBX inventory MUST NOT be cancelled
        Inventory ordinaryTop = mock(Inventory.class);
        when(ordinaryTop.getHolder()).thenReturn(null);
        InventoryClickEvent ordinaryClick = mockClickEvent(player, ordinaryTop, ordinaryTop, 0, ClickType.LEFT);
        guiManager.onInventoryClick(ordinaryClick);
        verify(ordinaryClick, never()).setCancelled(true);
    }

    @Test
    void enforcesIndependentSessionsExpirationQuitCleanupAndWrongOwnerProtection() {
        Player playerA = mockPlayer(UUID.randomUUID(), "AdminA", true);
        Player playerB = mockPlayer(UUID.randomUUID(), "AdminB", true);

        Inventory invA = openDashboardFor(playerA);
        Inventory invB = openDashboardFor(playerB);
        assertEquals(2, sessionManager.activeCount());

        BlbxInventoryHolder holderA = assertInstanceOf(BlbxInventoryHolder.class, invA.getHolder());
        BlbxInventoryHolder holderB = assertInstanceOf(BlbxInventoryHolder.class, invB.getHolder());
        assertNotEquals(holderA.sessionToken(), holderB.sessionToken());

        // Player B attempting to click Player A's menu must be rejected and closed
        InventoryClickEvent hijackClick = mockClickEvent(playerB, invA, invA, 10, ClickType.LEFT);
        guiManager.onInventoryClick(hijackClick);
        verify(hijackClick).setCancelled(true);
        verify(playerB).closeInventory();

        // Player A quits -> only Player A's session is removed
        PlayerQuitEvent quitEvent = mock(PlayerQuitEvent.class);
        when(quitEvent.getPlayer()).thenReturn(playerA);
        guiManager.onPlayerQuit(quitEvent);
        assertEquals(1, sessionManager.activeCount());
        assertTrue(sessionManager.getSession(playerA.getUniqueId()).isEmpty());
        assertTrue(sessionManager.getSession(playerB.getUniqueId()).isPresent());

        // Advance clock past session timeout -> Player B's session expires and click closes inventory
        clock.advance(Duration.ofMinutes(6));
        InventoryClickEvent expiredClick = mockClickEvent(playerB, invB, invB, 10, ClickType.LEFT);
        guiManager.onInventoryClick(expiredClick);
        verify(expiredClick).setCancelled(true);
        verify(playerB, atLeastOnce()).closeInventory();
        assertEquals(0, sessionManager.activeCount());
    }

    @Test
    void enforcesPermissionCheckOnEveryClickAndCloseCleansSession() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        Inventory inv = openDashboardFor(player);
        assertEquals(1, sessionManager.activeCount());

        // Revoke permission mid-session
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(false);
        InventoryClickEvent click = mockClickEvent(player, inv, inv, 10, ClickType.LEFT);
        guiManager.onInventoryClick(click);
        verify(click).setCancelled(true);
        verify(player).closeInventory();
        assertEquals(0, sessionManager.activeCount());

        // Re-open with permission and verify InventoryCloseEvent cleans up session
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
        Inventory reopened = openDashboardFor(player);
        assertEquals(1, sessionManager.activeCount());
        InventoryCloseEvent closeEvent = mock(InventoryCloseEvent.class);
        when(closeEvent.getInventory()).thenReturn(reopened);
        when(closeEvent.getPlayer()).thenReturn(player);
        guiManager.onInventoryClose(closeEvent);
        assertEquals(0, sessionManager.activeCount());
    }

    @Test
    void networkCriticalEditRequiresConfirmationAndSupportsCancellation() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        openDashboardFor(player);
        PaperGuiSessionManager.ActiveGuiSession active = sessionManager.getSession(player.getUniqueId()).orElseThrow();

        // Navigate to Network Settings
        int netSlot = findSlot(active.currentView(), MenuActionType.NAVIGATE, MenuSection.NETWORK_SETTINGS);
        clickSlot(player, topInventoryFor(active), netSlot, ClickType.LEFT);
        active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
        assertEquals(MenuSection.NETWORK_SETTINGS, active.currentView().section());

        // Stage manual interface change (eth0) -> requires explicit confirmation
        int stageSlot = active.currentView().entries().stream()
                .filter(e -> e.action().type() == MenuActionType.STAGE_EDIT
                        && "network-interface".equals(e.action().settingKey())
                        && "eth0".equals(e.action().proposedValue()))
                .findFirst()
                .orElseThrow()
                .slot();
        clickSlot(player, topInventoryFor(active), stageSlot, ClickType.LEFT);
        active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
        assertTrue(active.coreSession().pendingEdit().isPresent());
        assertTrue(active.coreSession().pendingEdit().get().requiresConfirmation());
        assertFalse(active.coreSession().pendingEdit().get().confirmed());

        // Cancel pending edit -> no config change applied
        clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_CANCEL, ClickType.LEFT);
        active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
        assertTrue(active.coreSession().pendingEdit().isEmpty());
        assertEquals("auto", adminService.currentConfig().networkInterface());

        // Stage again, confirm, then save -> config updated
        clickSlot(player, topInventoryFor(active), stageSlot, ClickType.LEFT);
        clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_CONFIRM, ClickType.LEFT);
        assertTrue(active.coreSession().pendingEdit().orElseThrow().confirmed());
        clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_SAVE, ClickType.LEFT);
        assertEquals("eth0", adminService.currentConfig().networkInterface());
    }

    @Test
    void motdChatInputValidatesRejectsInvalidAllowsCancelAndAppliesValid() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        openDashboardFor(player);
        PaperGuiSessionManager.ActiveGuiSession active = sessionManager.getSession(player.getUniqueId()).orElseThrow();

        // Navigate to MOTD Settings
        int motdNavSlot = findSlot(active.currentView(), MenuActionType.NAVIGATE, MenuSection.MOTD_SETTINGS);
        clickSlot(player, topInventoryFor(active), motdNavSlot, ClickType.LEFT);
        active = sessionManager.getSession(player.getUniqueId()).orElseThrow();

        // Request MOTD text input
        int editMotdSlot = active.currentView().entries().stream()
                .filter(e -> e.action().type() == MenuActionType.REQUEST_TEXT_INPUT)
                .findFirst()
                .orElseThrow()
                .slot();
        clickSlot(player, topInventoryFor(active), editMotdSlot, ClickType.LEFT);
        assertTrue(active.isAwaitingTextInput());

        // Submit invalid MOTD that becomes empty after protocol sanitization
        AsyncChatEvent invalidChat = mockChatEvent(player, "[MOTD][/MOTD]");
        guiManager.onAsyncChat(invalidChat);
        verify(invalidChat).setCancelled(true);
        assertTrue(active.coreSession().pendingEdit().isEmpty());

        // Request again and type 'cancel'
        clickSlot(player, topInventoryFor(active), editMotdSlot, ClickType.LEFT);
        AsyncChatEvent cancelChat = mockChatEvent(player, "cancel");
        guiManager.onAsyncChat(cancelChat);
        verify(cancelChat).setCancelled(true);
        assertFalse(active.isAwaitingTextInput());

        // Request again, submit valid MOTD, then save
        clickSlot(player, topInventoryFor(active), editMotdSlot, ClickType.LEFT);
        AsyncChatEvent validChat = mockChatEvent(player, "My LAN Server ({online}/{max})");
        guiManager.onAsyncChat(validChat);
        verify(validChat).setCancelled(true);
        assertTrue(active.coreSession().pendingEdit().isPresent());

        clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_SAVE, ClickType.LEFT);
        assertEquals("My LAN Server ({online}/{max})", adminService.currentConfig().motd());
    }

    @Test
    void languageSectionUpdatesActiveLocale() {
        Player player = mockPlayer(UUID.randomUUID(), "Admin", true);
        openDashboardFor(player);
        PaperGuiSessionManager.ActiveGuiSession active = sessionManager.getSession(player.getUniqueId()).orElseThrow();

        int langNavSlot = findSlot(active.currentView(), MenuActionType.NAVIGATE, MenuSection.LANGUAGE_SETTINGS);
        clickSlot(player, topInventoryFor(active), langNavSlot, ClickType.LEFT);
        active = sessionManager.getSession(player.getUniqueId()).orElseThrow();
        assertEquals(MenuSection.LANGUAGE_SETTINGS, active.currentView().section());

        int englishSlot = active.currentView().entries().stream()
                .filter(e -> e.action().type() == MenuActionType.STAGE_EDIT
                        && "language".equals(e.action().settingKey())
                        && "en-US".equals(e.action().proposedValue()))
                .findFirst()
                .orElseThrow()
                .slot();
        clickSlot(player, topInventoryFor(active), englishSlot, ClickType.LEFT);
        clickSlot(player, topInventoryFor(active), ControlPanelController.SLOT_SAVE, ClickType.LEFT);

        assertEquals(SupportedLocale.EN_US, adminService.activeLocale());
    }

    @Test
    void asyncChatDefersPermissionCheckAndProcessingToPlayerSchedulerAndPreventsDuplicates() {
        List<Runnable> queuedPlayerTasks = new ArrayList<>();
        PaperPlatformScheduler deferredScheduler = new PaperPlatformScheduler() {
            @Override
            public boolean isFoliaExperimental() {
                return true;
            }

            @Override
            public void runGlobal(Runnable task) {
                task.run();
            }

            @Override
            public void runForPlayer(Player player, Runnable task) {
                queuedPlayerTasks.add(task);
            }

            @Override
            public void runAsync(Runnable task) {
                task.run();
            }

            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                return new ScheduledTaskHandle() {
                    @Override
                    public void cancel() {
                    }

                    @Override
                    public boolean isCancelled() {
                        return false;
                    }
                };
            }

            @Override
            public void close() {
            }
        };

        PaperMenuRenderer deferredRenderer = new PaperMenuRenderer(
                server,
                ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                (material, title, loreLines, highlighted, palette) -> mock(ItemStack.class)
        );
        PaperGuiManager deferredGuiManager = new PaperGuiManager(
                controller,
                deferredRenderer,
                sessionManager,
                deferredScheduler,
                translations,
                BlbxLogger.noop()
        );

        Player player = mockPlayer(UUID.randomUUID(), "FoliaAdmin", true);
        ControlPanelSession coreSession = new ControlPanelSession(player.getName());
        MenuView initialView = controller.open(player::hasPermission, coreSession).join().updatedView();
        PaperGuiSessionManager.ActiveGuiSession active = sessionManager.openNewSession(
                player.getUniqueId(),
                coreSession,
                initialView
        );
        coreSession.navigateTo(MenuSection.MOTD_SETTINGS);
        coreSession.expectTextInput("motd");
        sessionManager.markAwaitingTextInput(active);

        // Reset invocation counts before simulating AsyncChatEvent off-thread
        org.mockito.Mockito.clearInvocations(player);

        AsyncChatEvent firstChat = mockChatEvent(player, "Thread-Safe MOTD");
        deferredGuiManager.onAsyncChat(firstChat);

        // Async thread must cancel event, queue onto player scheduler, and NEVER touch player.hasPermission()
        verify(firstChat).setCancelled(true);
        verify(player, never()).hasPermission(any(String.class));
        assertEquals(1, queuedPlayerTasks.size());
        assertTrue(active.coreSession().pendingEdit().isEmpty());

        // A second concurrent chat message must NOT be claimed or cancelled
        AsyncChatEvent secondChat = mockChatEvent(player, "Normal chat message");
        deferredGuiManager.onAsyncChat(secondChat);
        verify(secondChat, never()).setCancelled(true);
        assertEquals(1, queuedPlayerTasks.size());

        // Now execute on the player's entity scheduler thread -> permission checked & edit staged
        queuedPlayerTasks.remove(0).run();
        verify(player, atLeastOnce()).hasPermission(BlbxIdentity.ADMIN_PERMISSION);
        assertTrue(active.coreSession().pendingEdit().isPresent());
        assertEquals("Thread-Safe MOTD", active.coreSession().pendingEdit().get().proposedDisplayValue());
    }

    @Test
    void asyncChatAbortsCleanlyWhenSessionExpiresOrPermissionRevokedBeforePlayerThreadRuns() {
        List<Runnable> queuedPlayerTasks = new ArrayList<>();
        PaperPlatformScheduler deferredScheduler = new PaperPlatformScheduler() {
            @Override
            public boolean isFoliaExperimental() {
                return true;
            }

            @Override
            public void runGlobal(Runnable task) {
                task.run();
            }

            @Override
            public void runForPlayer(Player player, Runnable task) {
                queuedPlayerTasks.add(task);
            }

            @Override
            public void runAsync(Runnable task) {
                task.run();
            }

            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                return new ScheduledTaskHandle() {
                    @Override
                    public void cancel() {
                    }

                    @Override
                    public boolean isCancelled() {
                        return false;
                    }
                };
            }

            @Override
            public void close() {
            }
        };

        PaperMenuRenderer deferredRenderer = new PaperMenuRenderer(
                server,
                ServerRuntimeFlavor.FOLIA_EXPERIMENTAL,
                (material, title, loreLines, highlighted, palette) -> mock(ItemStack.class)
        );
        PaperGuiManager deferredGuiManager = new PaperGuiManager(
                controller,
                deferredRenderer,
                sessionManager,
                deferredScheduler,
                translations,
                BlbxLogger.noop()
        );

        // Case 1: session expires between async chat receipt and player-thread execution
        Player expiringPlayer = mockPlayer(UUID.randomUUID(), "ExpiringAdmin", true);
        ControlPanelSession expiringCore = new ControlPanelSession(expiringPlayer.getName());
        MenuView expiringView = controller.open(expiringPlayer::hasPermission, expiringCore).join().updatedView();
        PaperGuiSessionManager.ActiveGuiSession expiringSession = sessionManager.openNewSession(
                expiringPlayer.getUniqueId(),
                expiringCore,
                expiringView
        );
        expiringCore.navigateTo(MenuSection.MOTD_SETTINGS);
        expiringCore.expectTextInput("motd");
        sessionManager.markAwaitingTextInput(expiringSession);

        deferredGuiManager.onAsyncChat(mockChatEvent(expiringPlayer, "Late MOTD"));
        clock.advance(Duration.ofMinutes(10));
        queuedPlayerTasks.remove(0).run();
        assertTrue(expiringCore.pendingEdit().isEmpty());
        assertTrue(sessionManager.getSession(expiringPlayer.getUniqueId()).isEmpty());

        // Case 2: permission revoked between async chat receipt and player-thread execution
        Player revokedPlayer = mockPlayer(UUID.randomUUID(), "RevokedAdmin", true);
        ControlPanelSession revokedCore = new ControlPanelSession(revokedPlayer.getName());
        MenuView revokedView = controller.open(revokedPlayer::hasPermission, revokedCore).join().updatedView();
        PaperGuiSessionManager.ActiveGuiSession revokedSession = sessionManager.openNewSession(
                revokedPlayer.getUniqueId(),
                revokedCore,
                revokedView
        );
        revokedCore.navigateTo(MenuSection.MOTD_SETTINGS);
        revokedCore.expectTextInput("motd");
        sessionManager.markAwaitingTextInput(revokedSession);

        deferredGuiManager.onAsyncChat(mockChatEvent(revokedPlayer, "Unauthorized MOTD"));
        when(revokedPlayer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(false);
        queuedPlayerTasks.remove(0).run();
        assertTrue(revokedCore.pendingEdit().isEmpty());
        assertTrue(sessionManager.getSession(revokedPlayer.getUniqueId()).isEmpty());
    }

    private Inventory openDashboardFor(Player player) {
        AtomicReference<Inventory> opened = new AtomicReference<>();
        when(player.openInventory(any(Inventory.class))).thenAnswer(invocation -> {
            opened.set(invocation.getArgument(0));
            return null;
        });

        ControlPanelSession coreSession = new ControlPanelSession(player.getName());
        MenuView initialView = controller.open(player::hasPermission, coreSession).join().updatedView();
        guiManager.open(new PaperCommandSender(player, scheduler), coreSession, initialView);
        return opened.get();
    }

    private Inventory topInventoryFor(PaperGuiSessionManager.ActiveGuiSession active) {
        BlbxInventoryHolder holder = new BlbxInventoryHolder(
                active.playerUuid(),
                active.sessionToken(),
                active.currentView().section()
        );
        Inventory inv = mock(Inventory.class);
        when(inv.getHolder()).thenReturn(holder);
        when(inv.getSize()).thenReturn(MenuView.DEFAULT_CHEST_SIZE);
        holder.bindInventory(inv);
        return inv;
    }

    private void clickSlot(Player player, Inventory topInventory, int slot, ClickType clickType) {
        InventoryClickEvent event = mockClickEvent(player, topInventory, topInventory, slot, clickType);
        guiManager.onInventoryClick(event);
    }

    private static int findSlot(MenuView view, MenuActionType type, MenuSection targetSection) {
        return view.entries().stream()
                .filter(e -> e.action().type() == type && e.action().targetSection() == targetSection)
                .map(MenuEntry::slot)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No entry found for " + type + " -> " + targetSection));
    }

    private static InventoryClickEvent mockClickEvent(
            Player player,
            Inventory topInventory,
            Inventory clickedInventory,
            int slot,
            ClickType clickType
    ) {
        InventoryView view = mock(InventoryView.class);
        when(view.getTopInventory()).thenReturn(topInventory);

        InventoryClickEvent event = mock(InventoryClickEvent.class);
        when(event.getView()).thenReturn(view);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getClickedInventory()).thenReturn(clickedInventory);
        when(event.getSlot()).thenReturn(slot);
        when(event.getClick()).thenReturn(clickType);
        when(event.getSlotType()).thenReturn(InventoryType.SlotType.CONTAINER);
        when(event.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        return event;
    }

    private static AsyncChatEvent mockChatEvent(Player player, String message) {
        AsyncChatEvent event = mock(AsyncChatEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.message()).thenReturn(Component.text(message));
        return event;
    }

    private static Player mockPlayer(UUID uuid, String name, boolean admin) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    private static final class ImmediateScheduler implements PaperPlatformScheduler {
        @Override
        public boolean isFoliaExperimental() {
            return false;
        }

        @Override
        public void runGlobal(Runnable task) {
            task.run();
        }

        @Override
        public void runForPlayer(Player player, Runnable task) {
            task.run();
        }

        @Override
        public void runAsync(Runnable task) {
            task.run();
        }

        @Override
        public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            return new ScheduledTaskHandle() {
                @Override
                public void cancel() {
                }

                @Override
                public boolean isCancelled() {
                    return false;
                }
            };
        }

        @Override
        public void close() {
        }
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
