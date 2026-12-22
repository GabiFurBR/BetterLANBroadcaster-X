package com.betterlanbroadcasterx.core.menu;

import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlPanelControllerTest {

    private static final NetworkInterfaceDescriptor ETH0 = new NetworkInterfaceDescriptor(
            "eth0", "Ethernet Adapter", List.of("192.168.1.10"), true, false, true, false, false
    );
    private static final NetworkInterfaceDescriptor VPN0 = new NetworkInterfaceDescriptor(
            "vpn0", "Radmin VPN", List.of("26.10.20.30"), true, false, true, true, true
    );

    private static final PermissionSubject ADMIN = permission -> true;
    private static final PermissionSubject DENIED = permission -> false;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Builds 54-slot main dashboard and navigates across all 8 Control Panel sections")
    void buildsDashboardAndNavigatesAllSections() throws IOException {
        PanelHarness harness = createHarness();
        ControlPanelSession session = new ControlPanelSession("admin-1");

        MenuInteractionResult opened = harness.controller.open(ADMIN, session).join();
        assertTrue(opened.allowed());
        MenuView dashboard = opened.updatedView();
        assertNotNull(dashboard);
        assertEquals(MenuSection.MAIN_DASHBOARD, dashboard.section());
        assertEquals(54, dashboard.size());

        List<String> navIds = List.of(
                "dashboard.broadcasting",
                "dashboard.general",
                "dashboard.network",
                "dashboard.motd",
                "dashboard.language",
                "dashboard.diagnostics",
                "dashboard.information"
        );

        for (String navId : navIds) {
            MenuEntry navEntry = dashboard.findEntryById(navId).orElseThrow();
            MenuInteractionResult navResult = harness.controller.handleClick(ADMIN, session, dashboard, navEntry.slot()).join();
            assertTrue(navResult.allowed());
            assertNotNull(navResult.updatedView());
            assertEquals(navEntry.action().targetSection(), navResult.updatedView().section());

            if (navResult.updatedView().section() == MenuSection.LANGUAGE_SETTINGS) {
                long localeEntries = navResult.updatedView().entries().stream()
                        .filter(e -> e.id().startsWith("language.select."))
                        .count();
                assertEquals(18L, localeEntries);
            }

            // Navigate back to Main Dashboard via Back slot.
            MenuInteractionResult back = harness.controller.handleClick(
                    ADMIN,
                    session,
                    navResult.updatedView(),
                    ControlPanelController.SLOT_BACK
            ).join();
            assertEquals(MenuSection.MAIN_DASHBOARD, back.updatedView().section());
            dashboard = back.updatedView();
        }
    }

    @Test
    @DisplayName("Enforces confirmation for network-critical edits, supports cancellation, and saves through admin service")
    void safeEditingWorkflowWithConfirmationAndCancellation() throws IOException {
        PanelHarness harness = createHarness();
        ControlPanelSession session = new ControlPanelSession("admin-2");

        MenuView dashboard = harness.controller.open(ADMIN, session).join().updatedView();
        MenuEntry networkNav = dashboard.findEntryById("dashboard.network").orElseThrow();
        MenuView networkView = harness.controller.handleClick(ADMIN, session, dashboard, networkNav.slot()).join().updatedView();

        // Click manual interface selection for vpn0 -> stages network-critical pending edit.
        MenuEntry vpnEntry = networkView.findEntryById("network.interface.select.vpn0").orElseThrow();
        MenuView stagedView = harness.controller.handleClick(ADMIN, session, networkView, vpnEntry.slot()).join().updatedView();

        assertNotNull(stagedView.pendingEdit());
        assertTrue(stagedView.pendingEdit().requiresConfirmation());
        assertFalse(stagedView.pendingEdit().confirmed());
        assertTrue(stagedView.findEntryById("edit.confirm").isPresent());

        // Attempting to save before confirmation must NOT persist or change runtime config.
        MenuInteractionResult unconfirmedSave = harness.controller.handleClick(
                ADMIN, session, stagedView, ControlPanelController.SLOT_SAVE
        ).join();
        assertEquals("auto", harness.adminService.currentConfig().networkInterface());
        assertNotNull(unconfirmedSave.updatedView().pendingEdit());

        // Confirm, then save -> applies and persists via BlbxAdminService.
        MenuView confirmedView = harness.controller.handleClick(
                ADMIN, session, stagedView, ControlPanelController.SLOT_CONFIRM
        ).join().updatedView();
        assertTrue(confirmedView.pendingEdit().confirmed());

        MenuView savedView = harness.controller.handleClick(
                ADMIN, session, confirmedView, ControlPanelController.SLOT_SAVE
        ).join().updatedView();
        assertNull(savedView.pendingEdit());
        assertEquals("vpn0", harness.adminService.currentConfig().networkInterface());
        assertEquals("vpn0", harness.configStore.reload().networkInterface());

        // Stage another edit (toggle exclusion) and cancel -> zero changes persisted.
        MenuEntry excludeEth = savedView.findEntryById("network.interface.exclude.eth0").orElseThrow();
        MenuView stagedExclude = harness.controller.handleClick(ADMIN, session, savedView, excludeEth.slot()).join().updatedView();
        assertNotNull(stagedExclude.pendingEdit());

        MenuView cancelledView = harness.controller.handleClick(
                ADMIN, session, stagedExclude, ControlPanelController.SLOT_CANCEL
        ).join().updatedView();
        assertNull(cancelledView.pendingEdit());
        assertTrue(harness.adminService.currentConfig().networkInterfaceExcludes().isEmpty());
    }

    @Test
    @DisplayName("Validates MOTD text input without assuming anvil UI and updates sanitized preview before saving")
    void motdEditingWorkflowAndValidation() throws IOException {
        PanelHarness harness = createHarness();
        ControlPanelSession session = new ControlPanelSession("admin-3");

        MenuView dashboard = harness.controller.open(ADMIN, session).join().updatedView();
        MenuView motdView = harness.controller.handleClick(
                ADMIN, session, dashboard, dashboard.findEntryById("dashboard.motd").orElseThrow().slot()
        ).join().updatedView();

        // Click Edit MOTD -> emits platform-neutral text input request.
        MenuInteractionResult promptResult = harness.controller.handleClick(
                ADMIN, session, motdView, motdView.findEntryById("motd.edit").orElseThrow().slot()
        ).join();
        assertTrue(promptResult.requestsTextInput());
        assertNotNull(promptResult.textInputPrompt());

        // Submit invalid MOTD containing only protocol markers -> rejected safely.
        MenuInteractionResult invalidSubmit = harness.controller.submitTextInput(ADMIN, session, "[MOTD][/MOTD]").join();
        assertNull(invalidSubmit.updatedView().pendingEdit());
        assertEquals("A Minecraft Server", harness.adminService.currentConfig().motd());

        // Submit valid MOTD -> staged with sanitized preview -> saved via admin service.
        MenuInteractionResult validSubmit = harness.controller.submitTextInput(
                ADMIN, session, "Lobby [AD] [{online}/{max}]"
        ).join();
        assertNotNull(validSubmit.updatedView().pendingEdit());
        MenuEntry preview = validSubmit.updatedView().findEntryById("motd.sanitized_preview").orElseThrow();
        assertEquals(List.of("Lobby  [{online}/{max}]"), preview.lore());

        MenuView saved = harness.controller.handleClick(
                ADMIN, session, validSubmit.updatedView(), ControlPanelController.SLOT_SAVE
        ).join().updatedView();
        assertNull(saved.pendingEdit());
        assertEquals("Lobby [AD] [{online}/{max}]", harness.adminService.currentConfig().motd());
        assertEquals("Lobby [AD] [{online}/{max}]", harness.configStore.reload().motd());
    }

    @Test
    @DisplayName("Denies Control Panel open, click, and text-input operations for unauthorized viewers")
    void enforcesPermissionsOnAllMenuOperations() throws IOException {
        PanelHarness harness = createHarness();
        ControlPanelSession session = new ControlPanelSession("guest");

        MenuInteractionResult deniedOpen = harness.controller.open(DENIED, session).join();
        assertFalse(deniedOpen.allowed());
        assertTrue(deniedOpen.shouldClose());

        MenuView validView = harness.controller.open(ADMIN, session).join().updatedView();
        assertFalse(harness.controller.handleClick(DENIED, session, validView, 10).join().allowed());
        assertFalse(harness.controller.submitTextInput(DENIED, session, "Hacked MOTD").join().allowed());
        assertEquals("A Minecraft Server", harness.adminService.currentConfig().motd());
    }

    @Test
    @DisplayName("Shows the bStats toggle only on platforms that really collect metrics")
    void metricsToggleOnlyWhenSupported() throws IOException {
        PanelHarness harness = createHarness();
        ControlPanelController withMetrics =
                new ControlPanelController(harness.adminService, new YamlTranslationService(), true);

        assertFalse(hasMetricsToggle(harness.controller));
        assertTrue(hasMetricsToggle(withMetrics));
    }

    private static boolean hasMetricsToggle(ControlPanelController controller) {
        ControlPanelSession session = new ControlPanelSession("admin");
        session.navigateTo(MenuSection.GENERAL_SETTINGS);
        return controller.render(ADMIN, session).join().updatedView().entries().stream()
                .anyMatch(entry -> entry.id().equals("general.metrics"));
    }

    private PanelHarness createHarness() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        BroadcastConfig initial = BroadcastConfig.builder().language(SupportedLocale.EN_US.code()).build();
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
                () -> List.of(ETH0, VPN0),
                new NetworkInterfaceSelector(),
                transport,
                new ServerStatusProvider() {
                    @Override
                    public PlaceholderContext placeholderContext() {
                        return new PlaceholderContext(4, 20);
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
                () -> List.of(ETH0, VPN0),
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                initial,
                "2.1.0"
        );

        ControlPanelController controller = new ControlPanelController(adminService, translations);
        return new PanelHarness(store, adminService, controller);
    }

    private record PanelHarness(
            YamlConfigStore configStore,
            DefaultBlbxAdminService adminService,
            ControlPanelController controller
    ) {
    }
}
