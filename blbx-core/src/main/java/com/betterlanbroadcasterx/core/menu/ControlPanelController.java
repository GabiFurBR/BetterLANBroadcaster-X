package com.betterlanbroadcasterx.core.menu;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.AdminDiagnostics;
import com.betterlanbroadcasterx.core.admin.AdminOperationResult;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.InterfaceDiagnostics;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigValidationException;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Platform-independent controller for the 54-slot chest-style BLBX Control Panel.
 *
 * <p>All configuration mutations and lifecycle operations are delegated exclusively to
 * {@link BlbxAdminService}. Never imports Minecraft inventory/item types or modifies YAML directly.</p>
 */
public final class ControlPanelController {

    public static final int SLOT_BACK = 45;
    public static final int SLOT_PREV_PAGE = 46;
    public static final int SLOT_PENDING_INFO = 47;
    public static final int SLOT_CONFIRM = 48;
    public static final int SLOT_SAVE = 49;
    public static final int SLOT_CANCEL = 50;
    public static final int SLOT_NEXT_PAGE = 52;
    public static final int SLOT_CLOSE = 53;

    private static final int NETWORK_INTERFACES_PER_PAGE = 9;
    private static final List<Long> INTERVAL_PRESETS_MS = List.of(500L, 1_000L, 1_500L, 3_000L, 5_000L);
    private static final Set<String> CRITICAL_NETWORK_KEYS = Set.of(
            "network-interface",
            "network-interface-exclude",
            "broadcast-port",
            "multicast-address",
            "multicast-port",
            "ttl"
    );

    private final BlbxAdminService adminService;
    private final TranslationService translationService;
    private final boolean metricsSupported;

    public ControlPanelController(BlbxAdminService adminService, TranslationService translationService) {
        this(adminService, translationService, false);
    }

    /**
     * @param metricsSupported whether this platform really collects bStats; the toggle is hidden otherwise
     */
    public ControlPanelController(
            BlbxAdminService adminService,
            TranslationService translationService,
            boolean metricsSupported
    ) {
        this.metricsSupported = metricsSupported;
        this.adminService = Objects.requireNonNull(adminService, "adminService must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
    }

    /**
     * Opens the Control Panel at {@link MenuSection#MAIN_DASHBOARD} after verifying admin permission.
     */
    public CompletableFuture<MenuInteractionResult> open(PermissionSubject viewer, ControlPanelSession session) {
        Objects.requireNonNull(viewer, "viewer must not be null");
        Objects.requireNonNull(session, "session must not be null");
        if (!viewer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return CompletableFuture.completedFuture(
                    MenuInteractionResult.denied(translationService.translate("command.permission_denied"))
            );
        }
        session.navigateTo(MenuSection.MAIN_DASHBOARD);
        session.clearPendingEdit();
        return renderCurrentSection(session, null);
    }

    /**
     * Renders the active section of {@code session} without mutating state.
     */
    public CompletableFuture<MenuInteractionResult> render(PermissionSubject viewer, ControlPanelSession session) {
        Objects.requireNonNull(viewer, "viewer must not be null");
        Objects.requireNonNull(session, "session must not be null");
        if (!viewer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return CompletableFuture.completedFuture(
                    MenuInteractionResult.denied(translationService.translate("command.permission_denied"))
            );
        }
        return renderCurrentSection(session, null);
    }

    /**
     * Handles a slot click on a rendered {@link MenuView}, enforcing permissions and safe edit rules.
     */
    public CompletableFuture<MenuInteractionResult> handleClick(
            PermissionSubject viewer,
            ControlPanelSession session,
            MenuView currentView,
            int clickedSlot
    ) {
        Objects.requireNonNull(viewer, "viewer must not be null");
        Objects.requireNonNull(session, "session must not be null");
        Objects.requireNonNull(currentView, "currentView must not be null");

        if (!viewer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return CompletableFuture.completedFuture(
                    MenuInteractionResult.denied(translationService.translate("command.permission_denied"))
            );
        }

        Optional<MenuEntry> entryOpt = currentView.findEntryBySlot(clickedSlot);
        if (entryOpt.isEmpty() || !entryOpt.get().enabled()) {
            return CompletableFuture.completedFuture(MenuInteractionResult.rendered(currentView, null));
        }

        MenuAction action = entryOpt.get().action();
        return switch (action.type()) {
            case NONE -> CompletableFuture.completedFuture(MenuInteractionResult.rendered(currentView, null));
            case CLOSE -> {
                session.clearPendingEdit();
                yield CompletableFuture.completedFuture(
                        MenuInteractionResult.closed(translationService.translate("menu.navigation.close"))
                );
            }
            case NAVIGATE -> {
                session.navigateTo(action.targetSection());
                yield renderCurrentSection(session, null);
            }
            case CHANGE_PAGE -> {
                session.setPage(action.targetPage());
                yield renderCurrentSection(session, null);
            }
            case TOGGLE_BROADCAST -> handleToggleBroadcast(session);
            case RELOAD_ALL -> handleReloadAll(session);
            case STAGE_EDIT -> handleStageEdit(session, action.settingKey(), action.proposedValue());
            case CONFIRM_PENDING_EDIT -> handleConfirmPending(session);
            case CANCEL_PENDING_EDIT -> handleCancelPending(session);
            case SAVE_PENDING_EDIT -> handleSavePending(session);
            case REQUEST_TEXT_INPUT -> handleRequestTextInput(session, currentView, action.settingKey());
        };
    }

    /**
     * Submits platform-neutral text input (for example from chat or dialog) for an active edit request
     * such as {@code motd}, validating and staging it as a {@link PendingConfigEdit}.
     */
    public CompletableFuture<MenuInteractionResult> submitTextInput(
            PermissionSubject viewer,
            ControlPanelSession session,
            String rawInput
    ) {
        Objects.requireNonNull(viewer, "viewer must not be null");
        Objects.requireNonNull(session, "session must not be null");

        if (!viewer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return CompletableFuture.completedFuture(
                    MenuInteractionResult.denied(translationService.translate("command.permission_denied"))
            );
        }

        String settingKey = session.pendingTextInputKey().orElse("motd");
        return handleStageEdit(session, settingKey, rawInput);
    }

    private CompletableFuture<MenuInteractionResult> handleToggleBroadcast(ControlPanelSession session) {
        BroadcasterStatus status = adminService.broadcasterStatus();
        CompletableFuture<AdminOperationResult<BroadcasterStatus>> operation = status.isRunning()
                ? adminService.stopBroadcasting()
                : adminService.startBroadcasting();
        return operation.thenCompose(result -> {
            String message = translationService.translate(result.messageKey(), result.messageArgs());
            return renderCurrentSection(session, message);
        });
    }

    private CompletableFuture<MenuInteractionResult> handleReloadAll(ControlPanelSession session) {
        session.clearPendingEdit();
        return adminService.reloadAll().thenCompose(result -> {
            String message = translationService.translate(result.messageKey(), result.messageArgs());
            return renderCurrentSection(session, message);
        });
    }

    private CompletableFuture<MenuInteractionResult> handleStageEdit(
            ControlPanelSession session,
            String settingKey,
            String proposedValue
    ) {
        BroadcastConfig current = adminService.currentConfig();
        try {
            PendingConfigEdit pending = buildValidatedPendingEdit(current, settingKey, proposedValue);
            session.stagePendingEdit(pending);
            String feedback = pending.requiresConfirmation()
                    ? translationService.translate("menu.settings.confirm_required")
                    : translationService.translate(
                            "menu.settings.pending_detail",
                            Map.of("current", pending.currentDisplayValue(), "proposed", pending.proposedDisplayValue())
                    );
            return renderCurrentSection(session, feedback);
        } catch (ConfigValidationException | IllegalArgumentException exception) {
            String error = exception.getMessage() != null ? exception.getMessage() : exception.getClass().getSimpleName();
            String feedback = translationService.translate("menu.settings.invalid", Map.of("error", error));
            return renderCurrentSection(session, feedback);
        }
    }

    private CompletableFuture<MenuInteractionResult> handleConfirmPending(ControlPanelSession session) {
        if (session.pendingEdit().isEmpty()) {
            return renderCurrentSection(session, translationService.translate("menu.settings.no_pending"));
        }
        session.confirmPendingEdit();
        return renderCurrentSection(session, translationService.translate("menu.settings.confirmed"));
    }

    private CompletableFuture<MenuInteractionResult> handleCancelPending(ControlPanelSession session) {
        if (session.pendingEdit().isEmpty()) {
            return renderCurrentSection(session, translationService.translate("menu.settings.no_pending"));
        }
        session.clearPendingEdit();
        return renderCurrentSection(session, translationService.translate("menu.settings.cancelled"));
    }

    private CompletableFuture<MenuInteractionResult> handleSavePending(ControlPanelSession session) {
        Optional<PendingConfigEdit> pendingOpt = session.pendingEdit();
        if (pendingOpt.isEmpty()) {
            return renderCurrentSection(session, translationService.translate("menu.settings.no_pending"));
        }

        PendingConfigEdit pending = pendingOpt.get();
        if (!pending.canSave()) {
            return renderCurrentSection(session, translationService.translate("menu.settings.confirm_required"));
        }

        CompletableFuture<AdminOperationResult<BroadcastConfig>> saveOperation = "language".equals(pending.settingKey())
                ? adminService.selectLanguage(pending.proposedDisplayValue())
                : adminService.applyConfig(pending.proposedConfig());

        return saveOperation.thenCompose(result -> {
            if (result.success()) {
                session.clearPendingEdit();
                String feedback = translationService.translate(
                        "menu.settings.saved",
                        Map.of("key", pending.settingKey())
                );
                return renderCurrentSection(session, feedback);
            }
            String feedback = translationService.translate(result.messageKey(), result.messageArgs());
            return renderCurrentSection(session, feedback);
        });
    }

    private CompletableFuture<MenuInteractionResult> handleRequestTextInput(
            ControlPanelSession session,
            MenuView currentView,
            String settingKey
    ) {
        session.expectTextInput(settingKey);
        String prompt = translationService.translate("menu.motd.edit_prompt");
        return CompletableFuture.completedFuture(MenuInteractionResult.textInput(prompt, currentView));
    }

    private PendingConfigEdit buildValidatedPendingEdit(
            BroadcastConfig current,
            String settingKey,
            String proposedValue
    ) {
        boolean critical = CRITICAL_NETWORK_KEYS.contains(settingKey);
        BroadcastConfig.Builder builder = current.toBuilder();
        String currentDisplay;
        String proposedDisplay;

        switch (settingKey) {
            case "broadcast-enabled" -> {
                boolean value = parseStrictBoolean(proposedValue);
                currentDisplay = Boolean.toString(current.broadcastEnabled());
                proposedDisplay = Boolean.toString(value);
                builder.broadcastEnabled(value);
            }
            case "broadcast-delay-ms" -> {
                long value = parseStrictLong(proposedValue, "broadcast-delay-ms");
                currentDisplay = current.broadcastIntervalMs() + " ms";
                proposedDisplay = value + " ms";
                builder.broadcastIntervalMs(value);
            }
            case "broadcast-port" -> {
                int port = ConfigValidator.parseServerPort(proposedValue);
                currentDisplay = current.isAutoPort() ? "auto" : Integer.toString(current.serverPort());
                proposedDisplay = port == 0 ? "auto" : Integer.toString(port);
                builder.serverPort(port);
            }
            case "debug" -> {
                boolean value = parseStrictBoolean(proposedValue);
                currentDisplay = Boolean.toString(current.debug());
                proposedDisplay = Boolean.toString(value);
                builder.debug(value);
            }
            case "metrics-enabled" -> {
                boolean value = parseStrictBoolean(proposedValue);
                currentDisplay = Boolean.toString(current.metricsEnabled());
                proposedDisplay = Boolean.toString(value);
                builder.metricsEnabled(value);
            }
            case "update-check" -> {
                boolean value = parseStrictBoolean(proposedValue);
                currentDisplay = Boolean.toString(current.updateCheck());
                proposedDisplay = Boolean.toString(value);
                builder.updateCheck(value);
            }
            case "language" -> {
                SupportedLocale target = SupportedLocale.parse(proposedValue)
                        .orElseThrow(() -> new ConfigValidationException("Unsupported locale: " + proposedValue));
                currentDisplay = adminService.activeLocale().code();
                proposedDisplay = target.code();
                builder.language(target.code());
            }
            case "network-interface" -> {
                String validated = ConfigValidator.validateNetworkInterface(proposedValue);
                currentDisplay = current.networkInterface();
                proposedDisplay = validated;
                builder.networkInterface(validated);
            }
            case "network-interface-exclude" -> {
                if (proposedValue == null || proposedValue.isBlank()) {
                    throw new ConfigValidationException("Exclusion entry must not be blank.");
                }
                String entry = proposedValue.trim();
                List<String> nextExcludes = new ArrayList<>(current.networkInterfaceExcludes());
                boolean removed = nextExcludes.removeIf(existing -> existing.equalsIgnoreCase(entry));
                if (!removed) {
                    nextExcludes.add(entry);
                }
                currentDisplay = current.networkInterfaceExcludes().toString();
                proposedDisplay = nextExcludes.toString();
                builder.networkInterfaceExcludes(nextExcludes);
            }
            case "motd" -> {
                ConfigValidator.validateMotd(proposedValue);
                String sanitized = LanPacketCodec.sanitizeMotd(proposedValue);
                if (sanitized.isBlank()) {
                    throw new ConfigValidationException("MOTD becomes empty after protocol sanitization.");
                }
                currentDisplay = current.motd();
                proposedDisplay = proposedValue;
                builder.motd(proposedValue);
            }
            default -> throw new ConfigValidationException("Unknown editable setting key: " + settingKey);
        }

        BroadcastConfig proposedConfig = builder.build();
        return new PendingConfigEdit(
                settingKey,
                currentDisplay,
                proposedDisplay,
                proposedConfig,
                critical,
                !critical
        );
    }

    private CompletableFuture<MenuInteractionResult> renderCurrentSection(
            ControlPanelSession session,
            String feedbackMessage
    ) {
        MenuSection section = session.currentSection();
        if (section == MenuSection.NETWORK_SETTINGS || section == MenuSection.DIAGNOSTICS) {
            return adminService.diagnostics().thenApply(diagResult -> {
                AdminDiagnostics diagnostics = diagResult.value();
                MenuView view = section == MenuSection.NETWORK_SETTINGS
                        ? buildNetworkSettingsView(session, diagnostics)
                        : buildDiagnosticsView(session, diagnostics);
                return MenuInteractionResult.rendered(view, feedbackMessage);
            });
        }

        MenuView view = switch (section) {
            case MAIN_DASHBOARD -> buildMainDashboardView(session);
            case BROADCASTING -> buildBroadcastingView(session);
            case GENERAL_SETTINGS -> buildGeneralSettingsView(session);
            case MOTD_SETTINGS -> buildMotdSettingsView(session);
            case LANGUAGE_SETTINGS -> buildLanguageSettingsView(session);
            case INFORMATION -> buildInformationView(session);
            default -> buildMainDashboardView(session);
        };
        return CompletableFuture.completedFuture(MenuInteractionResult.rendered(view, feedbackMessage));
    }

    private MenuView buildMainDashboardView(ControlPanelSession session) {
        BroadcastConfig config = adminService.currentConfig();
        BroadcasterStatus status = adminService.broadcasterStatus();
        List<MenuEntry> entries = new ArrayList<>();

        MenuIcon stateIcon = switch (status.state()) {
            case RUNNING -> MenuIcon.STATUS_RUNNING;
            case FAILED -> MenuIcon.STATUS_FAILED;
            default -> MenuIcon.STATUS_STOPPED;
        };
        String toggleTitle = status.isRunning()
                ? translationService.translate("menu.main.toggle_stop")
                : translationService.translate("menu.main.toggle_start");

        entries.add(new MenuEntry(
                10,
                "dashboard.toggle_broadcast",
                stateIcon,
                toggleTitle,
                List.of(
                        translationService.translate("command.status.state", Map.of("state", status.state().name())),
                        translationService.translate("command.status.interval", Map.of("interval", Long.toString(config.broadcastIntervalMs()))),
                        translationService.translate("command.status.configured_interface", Map.of("interface", config.networkInterface()))
                ),
                MenuAction.toggleBroadcast(),
                status.isRunning(),
                true
        ));

        entries.add(new MenuEntry(
                12,
                "dashboard.broadcasting",
                MenuIcon.CLOCK,
                translationService.translate("menu.main.broadcasting"),
                List.of(
                        translationService.translate("command.status.enabled", Map.of("value", enabledLabel(config.broadcastEnabled()))),
                        translationService.translate("command.status.interval", Map.of("interval", Long.toString(config.broadcastIntervalMs())))
                ),
                MenuAction.navigate(MenuSection.BROADCASTING),
                false,
                true
        ));

        entries.add(new MenuEntry(
                14,
                "dashboard.general",
                MenuIcon.TOGGLE_ON,
                translationService.translate("menu.main.general"),
                List.of(
                        translationService.translate("command.info.locale", Map.of("locale", adminService.activeLocale().code()))
                ),
                MenuAction.navigate(MenuSection.GENERAL_SETTINGS),
                false,
                true
        ));

        entries.add(new MenuEntry(
                16,
                "dashboard.network",
                MenuIcon.NETWORK,
                translationService.translate("menu.main.network"),
                List.of(
                        translationService.translate("command.status.configured_interface", Map.of("interface", config.networkInterface())),
                        translationService.translate(
                                "command.status.multicast",
                                Map.of(
                                        "address", config.multicastAddress(),
                                        "port", Integer.toString(config.multicastPort()),
                                        "ttl", Integer.toString(config.ttl())
                                )
                        )
                ),
                MenuAction.navigate(MenuSection.NETWORK_SETTINGS),
                false,
                true
        ));

        entries.add(new MenuEntry(
                28,
                "dashboard.motd",
                MenuIcon.MOTD,
                translationService.translate("menu.main.motd"),
                List.of(config.motd()),
                MenuAction.navigate(MenuSection.MOTD_SETTINGS),
                false,
                true
        ));

        entries.add(new MenuEntry(
                30,
                "dashboard.language",
                MenuIcon.LANGUAGE,
                translationService.translate("menu.main.language"),
                List.of(adminService.activeLocale().displayName() + " (" + adminService.activeLocale().code() + ")"),
                MenuAction.navigate(MenuSection.LANGUAGE_SETTINGS),
                false,
                true
        ));

        entries.add(new MenuEntry(
                32,
                "dashboard.diagnostics",
                MenuIcon.DIAGNOSTICS,
                translationService.translate("menu.main.diagnostics"),
                List.of(
                        translationService.translate(
                                "command.status.stats",
                                Map.of(
                                        "cycles", Long.toString(status.cycles()),
                                        "sent", Long.toString(status.packetsSent()),
                                        "failed", Long.toString(status.packetsFailed())
                                )
                        )
                ),
                MenuAction.navigate(MenuSection.DIAGNOSTICS),
                false,
                true
        ));

        entries.add(new MenuEntry(
                34,
                "dashboard.information",
                MenuIcon.INFO,
                translationService.translate("menu.main.information"),
                List.of(BlbxIdentity.NAME + " v" + adminService.version()),
                MenuAction.navigate(MenuSection.INFORMATION),
                false,
                true
        ));

        appendFooterControls(entries, session, 0, 1, false);
        return new MenuView(
                MenuSection.MAIN_DASHBOARD,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.main.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildBroadcastingView(ControlPanelSession session) {
        BroadcastConfig config = adminService.currentConfig();
        BroadcasterStatus status = adminService.broadcasterStatus();
        List<MenuEntry> entries = new ArrayList<>();

        entries.add(new MenuEntry(
                11,
                "broadcasting.toggle",
                status.isRunning() ? MenuIcon.STATUS_RUNNING : MenuIcon.STATUS_STOPPED,
                status.isRunning()
                        ? translationService.translate("menu.main.toggle_stop")
                        : translationService.translate("menu.main.toggle_start"),
                List.of(translationService.translate("command.status.state", Map.of("state", status.state().name()))),
                MenuAction.toggleBroadcast(),
                status.isRunning(),
                true
        ));

        entries.add(new MenuEntry(
                15,
                "broadcasting.reload",
                MenuIcon.RELOAD,
                translationService.translate("menu.broadcasting.reload"),
                List.of(),
                MenuAction.reloadAll(),
                false,
                true
        ));

        int[] presetSlots = {20, 21, 22, 23, 24};
        for (int i = 0; i < INTERVAL_PRESETS_MS.size(); i++) {
            long preset = INTERVAL_PRESETS_MS.get(i);
            entries.add(new MenuEntry(
                    presetSlots[i],
                    "broadcasting.interval." + preset,
                    MenuIcon.CLOCK,
                    translationService.translate("menu.broadcasting.interval_preset", Map.of("interval", Long.toString(preset))),
                    List.of(translationService.translate("command.status.interval", Map.of("interval", Long.toString(config.broadcastIntervalMs())))),
                    MenuAction.stageEdit("broadcast-delay-ms", Long.toString(preset), false),
                    config.broadcastIntervalMs() == preset,
                    true
            ));
        }

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.BROADCASTING,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.broadcasting.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildGeneralSettingsView(ControlPanelSession session) {
        BroadcastConfig config = adminService.currentConfig();
        List<MenuEntry> entries = new ArrayList<>();

        entries.add(new MenuEntry(
                10,
                "general.broadcast_enabled",
                config.broadcastEnabled() ? MenuIcon.TOGGLE_ON : MenuIcon.TOGGLE_OFF,
                translationService.translate("menu.general.auto_start"),
                List.of(enabledLabel(config.broadcastEnabled())),
                MenuAction.stageEdit("broadcast-enabled", Boolean.toString(!config.broadcastEnabled()), false),
                config.broadcastEnabled(),
                true
        ));

        entries.add(new MenuEntry(
                12,
                "general.interval",
                MenuIcon.CLOCK,
                translationService.translate("menu.general.interval"),
                List.of(config.broadcastIntervalMs() + " ms"),
                MenuAction.navigate(MenuSection.BROADCASTING),
                false,
                true
        ));

        entries.add(new MenuEntry(
                14,
                "general.debug",
                config.debug() ? MenuIcon.TOGGLE_ON : MenuIcon.TOGGLE_OFF,
                translationService.translate("menu.general.debug"),
                List.of(enabledLabel(config.debug())),
                MenuAction.stageEdit("debug", Boolean.toString(!config.debug()), false),
                config.debug(),
                true
        ));

        if (metricsSupported) {
            entries.add(new MenuEntry(
                    16,
                    "general.metrics",
                    config.metricsEnabled() ? MenuIcon.TOGGLE_ON : MenuIcon.TOGGLE_OFF,
                    translationService.translate("menu.general.metrics"),
                    List.of(enabledLabel(config.metricsEnabled())),
                    MenuAction.stageEdit("metrics-enabled", Boolean.toString(!config.metricsEnabled()), false),
                    config.metricsEnabled(),
                    true
            ));
        }

        entries.add(new MenuEntry(
                20,
                "general.update_check",
                config.updateCheck() ? MenuIcon.TOGGLE_ON : MenuIcon.TOGGLE_OFF,
                translationService.translate("menu.general.update_check"),
                List.of(enabledLabel(config.updateCheck())),
                MenuAction.stageEdit("update-check", Boolean.toString(!config.updateCheck()), false),
                config.updateCheck(),
                true
        ));

        entries.add(new MenuEntry(
                22,
                "general.language",
                MenuIcon.LANGUAGE,
                translationService.translate("menu.general.language"),
                List.of(adminService.activeLocale().displayName() + " (" + adminService.activeLocale().code() + ")"),
                MenuAction.navigate(MenuSection.LANGUAGE_SETTINGS),
                false,
                true
        ));

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.GENERAL_SETTINGS,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.general.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildNetworkSettingsView(ControlPanelSession session, AdminDiagnostics diagnostics) {
        BroadcastConfig config = diagnostics != null ? diagnostics.config() : adminService.currentConfig();
        InterfaceDiagnostics ifaceDiag = diagnostics != null && diagnostics.interfaces() != null
                ? diagnostics.interfaces()
                : new InterfaceDiagnostics(List.of(), List.of(), List.of(), null);

        List<MenuEntry> entries = new ArrayList<>();

        entries.add(new MenuEntry(
                10,
                "network.auto_mode",
                MenuIcon.NETWORK,
                translationService.translate("menu.network.auto_mode"),
                List.of(translationService.translate("command.status.configured_interface", Map.of("interface", config.networkInterface()))),
                MenuAction.stageEdit("network-interface", ConfigValidator.AUTO_VALUE, true),
                config.isAutoInterface(),
                true
        ));

        entries.add(new MenuEntry(
                13,
                "network.multicast_info",
                MenuIcon.PROTOCOL,
                translationService.translate("menu.network.multicast_info"),
                List.of(
                        translationService.translate(
                                "command.status.multicast",
                                Map.of(
                                        "address", config.multicastAddress(),
                                        "port", Integer.toString(config.multicastPort()),
                                        "ttl", Integer.toString(config.ttl())
                                )
                        ),
                        translationService.translate(
                                "command.status.advertised_port",
                                Map.of("port", config.isAutoPort() ? "auto" : Integer.toString(config.serverPort()))
                        )
                ),
                MenuAction.none(),
                false,
                true
        ));

        List<NetworkInterfaceDescriptor> discovered = ifaceDiag.discovered();
        int totalPages = Math.max(1, (discovered.size() + NETWORK_INTERFACES_PER_PAGE - 1) / NETWORK_INTERFACES_PER_PAGE);
        int page = Math.min(session.currentPage(), totalPages - 1);
        session.setPage(page);

        int start = page * NETWORK_INTERFACES_PER_PAGE;
        int end = Math.min(discovered.size(), start + NETWORK_INTERFACES_PER_PAGE);
        if (discovered.isEmpty()) {
            entries.add(new MenuEntry(
                    22,
                    "network.interface.empty",
                    MenuIcon.WARNING,
                    translationService.translate("command.interfaces.empty"),
                    ifaceDiag.hasSelectionError()
                            ? List.of(translationService.translate(
                                    "command.interfaces.selection_error",
                                    Map.of("error", ifaceDiag.selectionError())))
                            : List.of(),
                    MenuAction.none(),
                    false,
                    false
            ));
        }
        for (int index = start; index < end; index++) {
            NetworkInterfaceDescriptor nic = discovered.get(index);
            int offset = index - start;
            boolean isSelected = ifaceDiag.selected().contains(nic);
            boolean isExcluded = ifaceDiag.excluded().contains(nic);

            MenuIcon icon = isSelected
                    ? MenuIcon.INTERFACE_ACTIVE
                    : (isExcluded ? MenuIcon.INTERFACE_EXCLUDED : MenuIcon.INTERFACE_INACTIVE);

            entries.add(new MenuEntry(
                    18 + offset,
                    "network.interface.select." + nic.name(),
                    icon,
                    translationService.translate("menu.network.interface_entry", Map.of("display", nic.displayName())),
                    List.of(
                            "Name: " + nic.name(),
                            "IPv4: " + nic.primaryIpv4().orElse(translationService.translate("common.none"))
                    ),
                    MenuAction.stageEdit("network-interface", nic.name(), true),
                    isSelected,
                    true
            ));

            entries.add(new MenuEntry(
                    27 + offset,
                    "network.interface.exclude." + nic.name(),
                    isExcluded ? MenuIcon.INTERFACE_EXCLUDED : MenuIcon.TOGGLE_OFF,
                    translationService.translate("menu.network.exclude_toggle", Map.of("name", nic.name())),
                    List.of(isExcluded
                            ? translationService.translate("command.interfaces.tag_excluded")
                            : translationService.translate("command.interfaces.tag_available")),
                    MenuAction.stageEdit("network-interface-exclude", nic.name(), true),
                    isExcluded,
                    true
            ));
        }

        appendFooterControls(entries, session, page, totalPages, true);
        return new MenuView(
                MenuSection.NETWORK_SETTINGS,
                MenuView.DEFAULT_CHEST_SIZE,
                page,
                totalPages,
                translationService.translate("menu.network.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildMotdSettingsView(ControlPanelSession session) {
        BroadcastConfig config = adminService.currentConfig();
        String previewSource = session.pendingEdit()
                .filter(edit -> "motd".equals(edit.settingKey()))
                .map(PendingConfigEdit::proposedDisplayValue)
                .orElse(config.motd());
        String sanitizedPreview = LanPacketCodec.sanitizeMotd(previewSource);

        List<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(
                11,
                "motd.current",
                MenuIcon.MOTD,
                translationService.translate("menu.motd.current"),
                List.of(config.motd()),
                MenuAction.none(),
                false,
                true
        ));
        entries.add(new MenuEntry(
                13,
                "motd.sanitized_preview",
                MenuIcon.PROTOCOL,
                translationService.translate("menu.motd.sanitized_preview"),
                List.of(sanitizedPreview),
                MenuAction.none(),
                false,
                true
        ));
        entries.add(new MenuEntry(
                15,
                "motd.edit",
                MenuIcon.MOTD,
                translationService.translate("menu.motd.edit_button"),
                List.of(translationService.translate("menu.motd.edit_prompt")),
                MenuAction.requestTextInput("motd"),
                false,
                true
        ));

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.MOTD_SETTINGS,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.motd.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildLanguageSettingsView(ControlPanelSession session) {
        SupportedLocale active = adminService.activeLocale();
        SupportedLocale[] locales = SupportedLocale.values();
        List<MenuEntry> entries = new ArrayList<>();

        // 18 locales fit cleanly in rows 1 and 2 (slots 9..26) of a 54-slot chest layout.
        for (int index = 0; index < locales.length; index++) {
            SupportedLocale locale = locales[index];
            entries.add(new MenuEntry(
                    9 + index,
                    "language.select." + locale.code(),
                    MenuIcon.LANGUAGE,
                    translationService.translate(
                            "menu.language.select_locale",
                            Map.of("display", locale.displayName(), "code", locale.code())
                    ),
                    List.of(locale.code()),
                    MenuAction.stageEdit("language", locale.code(), false),
                    locale == active,
                    true
            ));
        }

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.LANGUAGE_SETTINGS,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.language.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildDiagnosticsView(ControlPanelSession session, AdminDiagnostics diagnostics) {
        BroadcastConfig config = diagnostics != null ? diagnostics.config() : adminService.currentConfig();
        BroadcasterStatus status = diagnostics != null ? diagnostics.status() : adminService.broadcasterStatus();
        InterfaceDiagnostics ifaceDiag = diagnostics != null && diagnostics.interfaces() != null
                ? diagnostics.interfaces()
                : new InterfaceDiagnostics(List.of(), List.of(), List.of(), null);

        List<String> runtimeLore = new ArrayList<>();
        runtimeLore.add(translationService.translate("command.status.state", Map.of("state", status.state().name())));
        runtimeLore.add(translationService.translate(
                "command.status.advertised_port",
                Map.of("port", status.advertisedPort() > 0 ? Integer.toString(status.advertisedPort()) : "auto")
        ));
        runtimeLore.add(translationService.translate(
                "command.status.stats",
                Map.of(
                        "cycles", Long.toString(status.cycles()),
                        "sent", Long.toString(status.packetsSent()),
                        "failed", Long.toString(status.packetsFailed())
                )
        ));
        if (status.lastError() != null && !status.lastError().isBlank()) {
            runtimeLore.add(translationService.translate("command.status.last_error", Map.of("error", status.lastError())));
        }

        List<String> networkLore = new ArrayList<>();
        networkLore.add(translationService.translate(
                "command.status.multicast",
                Map.of(
                        "address", config.multicastAddress(),
                        "port", Integer.toString(config.multicastPort()),
                        "ttl", Integer.toString(config.ttl())
                )
        ));
        networkLore.add("Discovered: " + ifaceDiag.discovered().size()
                + " | Selected: " + ifaceDiag.selected().size()
                + " | Excluded: " + ifaceDiag.excluded().size());
        if (ifaceDiag.hasSelectionError()) {
            networkLore.add(translationService.translate(
                    "command.interfaces.selection_error",
                    Map.of("error", ifaceDiag.selectionError())
            ));
        }

        List<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(
                11,
                "diagnostics.runtime",
                MenuIcon.DIAGNOSTICS,
                translationService.translate("menu.diagnostics.runtime_summary"),
                runtimeLore,
                MenuAction.none(),
                false,
                true
        ));
        entries.add(new MenuEntry(
                15,
                "diagnostics.network",
                MenuIcon.NETWORK,
                translationService.translate("menu.diagnostics.network_summary"),
                networkLore,
                MenuAction.navigate(MenuSection.NETWORK_SETTINGS),
                false,
                true
        ));

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.DIAGNOSTICS,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.diagnostics.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private MenuView buildInformationView(ControlPanelSession session) {
        List<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(
                11,
                "info.about",
                MenuIcon.INFO,
                translationService.translate("menu.information.about"),
                List.of(
                        translationService.translate("command.info.version", Map.of("name", BlbxIdentity.NAME, "version", adminService.version())),
                        translationService.translate("command.info.slogan", Map.of("slogan", BlbxIdentity.SLOGAN)),
                        "License: GNU GPL v3.0"
                ),
                MenuAction.none(),
                false,
                true
        ));
        entries.add(new MenuEntry(
                15,
                "info.protocol",
                MenuIcon.PROTOCOL,
                translationService.translate("menu.information.protocol"),
                List.of(
                        translationService.translate(
                                "command.info.protocol",
                                Map.of(
                                        "address", LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS,
                                        "port", Integer.toString(LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT),
                                        "ttl", Integer.toString(LanDiscoveryProtocol.DEFAULT_TTL),
                                        "interval", Long.toString(LanDiscoveryProtocol.DEFAULT_INTERVAL_MS)
                                )
                        )
                ),
                MenuAction.none(),
                false,
                true
        ));

        appendFooterControls(entries, session, 0, 1, true);
        return new MenuView(
                MenuSection.INFORMATION,
                MenuView.DEFAULT_CHEST_SIZE,
                0,
                1,
                translationService.translate("menu.information.title"),
                entries,
                session.pendingEdit().orElse(null)
        );
    }

    private void appendFooterControls(
            List<MenuEntry> entries,
            ControlPanelSession session,
            int page,
            int totalPages,
            boolean includeBack
    ) {
        if (includeBack) {
            entries.add(new MenuEntry(
                    SLOT_BACK,
                    "nav.back",
                    MenuIcon.BACK,
                    translationService.translate("menu.navigation.back"),
                    List.of(),
                    MenuAction.navigate(MenuSection.MAIN_DASHBOARD),
                    false,
                    true
            ));
        }

        if (page > 0) {
            entries.add(new MenuEntry(
                    SLOT_PREV_PAGE,
                    "nav.prev_page",
                    MenuIcon.PREV_PAGE,
                    translationService.translate("menu.navigation.prev_page"),
                    List.of((page) + "/" + totalPages),
                    MenuAction.changePage(page - 1),
                    false,
                    true
            ));
        }

        Optional<PendingConfigEdit> pendingOpt = session.pendingEdit();
        if (pendingOpt.isPresent()) {
            PendingConfigEdit pending = pendingOpt.get();
            entries.add(new MenuEntry(
                    SLOT_PENDING_INFO,
                    "edit.pending_info",
                    pending.requiresConfirmation() && !pending.confirmed() ? MenuIcon.WARNING : MenuIcon.INFO,
                    translationService.translate("menu.settings.pending_title", Map.of("key", pending.settingKey())),
                    List.of(
                            translationService.translate(
                                    "menu.settings.pending_detail",
                                    Map.of("current", pending.currentDisplayValue(), "proposed", pending.proposedDisplayValue())
                            )
                    ),
                    MenuAction.none(),
                    false,
                    true
            ));

            if (pending.requiresConfirmation() && !pending.confirmed()) {
                entries.add(new MenuEntry(
                        SLOT_CONFIRM,
                        "edit.confirm",
                        MenuIcon.CONFIRM,
                        translationService.translate("menu.settings.confirm"),
                        List.of(translationService.translate("menu.settings.confirm_required")),
                        MenuAction.confirmPending(),
                        true,
                        true
                ));
            }

            entries.add(new MenuEntry(
                    SLOT_SAVE,
                    "edit.save",
                    MenuIcon.SAVE,
                    translationService.translate("menu.settings.save"),
                    List.of(pending.canSave()
                            ? translationService.translate("menu.settings.confirmed")
                            : translationService.translate("menu.settings.confirm_required")),
                    MenuAction.savePending(),
                    pending.canSave(),
                    true
            ));

            entries.add(new MenuEntry(
                    SLOT_CANCEL,
                    "edit.cancel",
                    MenuIcon.CANCEL,
                    translationService.translate("menu.settings.cancel"),
                    List.of(),
                    MenuAction.cancelPending(),
                    false,
                    true
            ));
        }

        if (page + 1 < totalPages) {
            entries.add(new MenuEntry(
                    SLOT_NEXT_PAGE,
                    "nav.next_page",
                    MenuIcon.NEXT_PAGE,
                    translationService.translate("menu.navigation.next_page"),
                    List.of((page + 2) + "/" + totalPages),
                    MenuAction.changePage(page + 1),
                    false,
                    true
            ));
        }

        entries.add(new MenuEntry(
                SLOT_CLOSE,
                "nav.close",
                MenuIcon.CANCEL,
                translationService.translate("menu.navigation.close"),
                List.of(),
                MenuAction.close(),
                false,
                true
        ));
    }

    private String enabledLabel(boolean enabled) {
        return translationService.translate(enabled ? "common.enabled" : "common.disabled");
    }

    private static boolean parseStrictBoolean(String raw) {
        if ("true".equalsIgnoreCase(raw)) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw)) {
            return false;
        }
        throw new ConfigValidationException("Expected boolean 'true' or 'false', got: " + raw);
    }

    private static long parseStrictLong(String raw, String key) {
        if (raw == null || raw.isBlank()) {
            throw new ConfigValidationException(key + " must not be blank.");
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException exception) {
            throw new ConfigValidationException("Invalid integer for " + key + ": " + raw, exception);
        }
    }
}
