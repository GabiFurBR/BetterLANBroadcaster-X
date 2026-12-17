package com.betterlanbroadcasterx.core.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.InterfaceDiagnostics;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Platform-independent command router, validator, and tab-completer for BetterLANBroadcasterX.
 *
 * <p>Recognizes roots {@code /blb}, {@code /blbx}, and {@code /betterlanbroadcaster}. All
 * administrative operations delegate to {@link BlbxAdminService}, sharing identical business logic
 * with {@link ControlPanelController}, and render consistent branded output using {@link BlbxPalette}.</p>
 */
public final class BlbxCommandRouter {

    public static final List<String> COMMAND_ROOTS = List.of("blb", "blbx", "betterlanbroadcaster");

    /** Every subcommand name, for platforms that must declare their command tree before startup. */
    public static final List<String> SUBCOMMAND_NAMES = List.copyOf(registerSubcommands().keySet());

    private static final String HEADER_RULE = BlbxPalette.BRAND_SECONDARY.legacyCode() + "╰────────────────────────────────────────";
    private static final String RAIL = BlbxPalette.BRAND_SECONDARY.legacyCode() + "│ ";

    private final BlbxAdminService adminService;
    private final TranslationService translationService;
    private final ControlPanelController controlPanelController;
    private final ControlPanelOpener controlPanelOpener;
    private final String platformDisplayName;
    private final Map<String, SubcommandDefinition> subcommands;

    public BlbxCommandRouter(
            BlbxAdminService adminService,
            TranslationService translationService,
            ControlPanelController controlPanelController,
            ControlPanelOpener controlPanelOpener
    ) {
        this(adminService, translationService, controlPanelController, controlPanelOpener, null);
    }

    public BlbxCommandRouter(
            BlbxAdminService adminService,
            TranslationService translationService,
            ControlPanelController controlPanelController,
            ControlPanelOpener controlPanelOpener,
            String platformDisplayName
    ) {
        this.adminService = Objects.requireNonNull(adminService, "adminService must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.controlPanelController = Objects.requireNonNull(controlPanelController, "controlPanelController must not be null");
        this.controlPanelOpener = controlPanelOpener;
        this.platformDisplayName = (platformDisplayName == null || platformDisplayName.isBlank())
                ? null
                : platformDisplayName.trim();
        this.subcommands = registerSubcommands();
    }

    public static boolean isSupportedRoot(String commandLabel) {
        if (commandLabel == null || commandLabel.isBlank()) {
            return false;
        }
        String normalized = commandLabel.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return COMMAND_ROOTS.contains(normalized);
    }

    public List<SubcommandDefinition> subcommands() {
        return List.copyOf(subcommands.values());
    }

    /**
     * Executes a BLBX command asynchronously and sends localized branded feedback to {@code context.sender()}.
     */
    public CompletableFuture<CommandExecutionResult> execute(CommandContext context) {
        Objects.requireNonNull(context, "context must not be null");
        CommandSender sender = context.sender();

        if (!sender.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            String message = formatFeedback(BlbxPalette.STATUS_ERROR, "✖", "command.permission_denied", Map.of());
            sender.sendMessage(message);
            return CompletableFuture.completedFuture(new CommandExecutionResult(
                    CommandExecutionResult.Status.PERMISSION_DENIED,
                    "command.permission_denied",
                    List.of(message)
            ));
        }

        List<String> args = context.arguments();
        if (args.isEmpty()) {
            return CompletableFuture.completedFuture(executeHelp(sender, context.rootLabel()));
        }

        String subcommand = args.get(0).toLowerCase(Locale.ROOT);
        return switch (subcommand) {
            case "help" -> args.size() == 1
                    ? CompletableFuture.completedFuture(executeHelp(sender, context.rootLabel()))
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " help"));
            case "menu" -> args.size() == 1
                    ? executeMenu(sender, context.rootLabel())
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " menu"));
            case "start" -> args.size() == 1
                    ? executeStart(sender)
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " start"));
            case "stop" -> args.size() == 1
                    ? executeStop(sender)
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " stop"));
            case "status" -> args.size() == 1
                    ? CompletableFuture.completedFuture(executeStatus(sender))
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " status"));
            case "reload" -> args.size() == 1
                    ? executeReload(sender)
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " reload"));
            case "info" -> args.size() == 1
                    ? CompletableFuture.completedFuture(executeInfo(sender))
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " info"));
            case "interfaces" -> args.size() == 1
                    ? executeInterfaces(sender)
                    : CompletableFuture.completedFuture(invalidUsage(sender, "/" + context.rootLabel() + " interfaces"));
            default -> {
                String message = formatFeedback(
                        BlbxPalette.STATUS_ERROR,
                        "✖",
                        "command.unknown_subcommand",
                        Map.of("subcommand", args.get(0), "label", context.rootLabel())
                );
                sender.sendMessage(message);
                yield CompletableFuture.completedFuture(new CommandExecutionResult(
                        CommandExecutionResult.Status.INVALID_USAGE,
                        "command.unknown_subcommand",
                        List.of(message)
                ));
            }
        };
    }

    /**
     * Produces platform-independent tab-completion suggestions without performing blocking I/O.
     */
    public List<String> suggest(CommandContext context) {
        Objects.requireNonNull(context, "context must not be null");
        if (!context.sender().hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }

        List<String> args = context.arguments();
        if (args.isEmpty()) {
            return List.copyOf(subcommands.keySet());
        }
        if (args.size() == 1) {
            String prefix = args.get(0).toLowerCase(Locale.ROOT);
            List<String> matches = new ArrayList<>();
            for (String name : subcommands.keySet()) {
                if (name.startsWith(prefix)) {
                    matches.add(name);
                }
            }
            return List.copyOf(matches);
        }
        return List.of();
    }

    public List<String> suggestLocales(String prefix) {
        String normalized = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String code : SupportedLocale.allCodes()) {
            if (code.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                matches.add(code);
            }
        }
        return List.copyOf(matches);
    }

    public List<String> suggestKnownInterfaces(String prefix) {
        String normalized = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        List<String> candidates = new ArrayList<>();
        candidates.add("auto");
        for (NetworkInterfaceDescriptor nic : adminService.broadcasterStatus().activeInterfaces()) {
            candidates.add(nic.name());
            nic.primaryIpv4().ifPresent(candidates::add);
        }
        List<String> matches = new ArrayList<>();
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(normalized) && !matches.contains(candidate)) {
                matches.add(candidate);
            }
        }
        return List.copyOf(matches);
    }

    private CommandExecutionResult executeHelp(CommandSender sender, String label) {
        List<String> lines = new ArrayList<>();
        lines.add(sectionHeader(stripBannerDecorators(translationService.translate("command.help.title"))));

        appendHelpGroup(lines, "Control", label, List.of("menu", "start", "stop"));
        appendHelpGroup(lines, "Monitoring", label, List.of("status", "interfaces", "info"));
        appendHelpGroup(lines, "Administration", label, List.of("reload", "help"));

        lines.add(BlbxPalette.BRAND_SECONDARY.legacyCode() + "╰─ "
                + BlbxPalette.TEXT_MUTED.legacyCode() + BlbxIdentity.SLOGAN);
        sendAll(sender, lines);
        return new CommandExecutionResult(CommandExecutionResult.Status.SUCCESS, "command.help.title", lines);
    }

    private void appendHelpGroup(List<String> lines, String groupName, String label, List<String> names) {
        lines.add(RAIL + BlbxPalette.BRAND_SECONDARY.legacyCode() + BlbxPalette.LEGACY_BOLD + groupName);
        for (String name : names) {
            SubcommandDefinition def = subcommands.get(name);
            if (def == null) {
                continue;
            }
            String description = translationService.translate(def.descriptionKey());
            lines.add(RAIL + " "
                    + BlbxPalette.BRAND_PRIMARY.legacyCode() + "/" + label + " " + def.usageSuffix()
                    + BlbxPalette.BRAND_DEEP.legacyCode() + " — "
                    + BlbxPalette.TEXT_MUTED.legacyCode() + description);
        }
    }

    private CompletableFuture<CommandExecutionResult> executeMenu(CommandSender sender, String label) {
        if (controlPanelOpener == null || !sender.supportsGraphicalMenu()) {
            String message = formatFeedback(
                    BlbxPalette.STATUS_WARNING,
                    "▲",
                    "command.menu.unsupported",
                    Map.of("label", label)
            );
            sender.sendMessage(message);
            return CompletableFuture.completedFuture(new CommandExecutionResult(
                    CommandExecutionResult.Status.UNSUPPORTED,
                    "command.menu.unsupported",
                    List.of(message)
            ));
        }

        ControlPanelSession session = new ControlPanelSession(sender.name());
        return controlPanelController.open(sender, session).thenApply(result -> {
            if (!result.allowed() || result.updatedView() == null) {
                String denied = formatFeedback(BlbxPalette.STATUS_ERROR, "✖", "command.permission_denied", Map.of());
                sender.sendMessage(denied);
                return new CommandExecutionResult(
                        CommandExecutionResult.Status.PERMISSION_DENIED,
                        "command.permission_denied",
                        List.of(denied)
                );
            }
            controlPanelOpener.open(sender, session, result.updatedView());
            String opened = formatFeedback(BlbxPalette.BRAND_PRIMARY, "›", "command.menu.opened", Map.of());
            sender.sendMessage(opened);
            return new CommandExecutionResult(
                    CommandExecutionResult.Status.SUCCESS,
                    "command.menu.opened",
                    List.of(opened)
            );
        });
    }

    private CompletableFuture<CommandExecutionResult> executeStart(CommandSender sender) {
        return adminService.startBroadcasting().thenApply(result -> {
            BlbxPalette color;
            String glyph;
            if (!result.success()) {
                color = BlbxPalette.STATUS_ERROR;
                glyph = "✖";
            } else if ("command.start.already_running".equals(result.messageKey())) {
                color = BlbxPalette.STATUS_WARNING;
                glyph = "▲";
            } else {
                color = BlbxPalette.STATUS_SUCCESS;
                glyph = "●";
            }
            String message = formatFeedback(color, glyph, result.messageKey(), result.messageArgs());
            sender.sendMessage(message);
            return new CommandExecutionResult(
                    result.success() ? CommandExecutionResult.Status.SUCCESS : CommandExecutionResult.Status.FAILURE,
                    result.messageKey(),
                    List.of(message)
            );
        });
    }

    private CompletableFuture<CommandExecutionResult> executeStop(CommandSender sender) {
        return adminService.stopBroadcasting().thenApply(result -> {
            BlbxPalette color;
            String glyph;
            if (!result.success()) {
                color = BlbxPalette.STATUS_ERROR;
                glyph = "✖";
            } else if ("command.stop.already_stopped".equals(result.messageKey())) {
                color = BlbxPalette.STATUS_WARNING;
                glyph = "▲";
            } else {
                color = BlbxPalette.STATUS_SUCCESS;
                glyph = "●";
            }
            String message = formatFeedback(color, glyph, result.messageKey(), result.messageArgs());
            sender.sendMessage(message);
            return new CommandExecutionResult(
                    result.success() ? CommandExecutionResult.Status.SUCCESS : CommandExecutionResult.Status.FAILURE,
                    result.messageKey(),
                    List.of(message)
            );
        });
    }

    private CommandExecutionResult executeStatus(CommandSender sender) {
        BroadcastConfig config = adminService.currentConfig();
        BroadcasterStatus status = adminService.broadcasterStatus();
        List<String> lines = new ArrayList<>();

        lines.add(sectionHeader(stripBannerDecorators(translationService.translate("command.status.title"))));
        lines.add(RAIL + formatStateLine(
                translationService.translate("command.status.state", Map.of("state", formatStateBadge(status.state())))
        ));

        String enabledColored = (config.broadcastEnabled()
                ? BlbxPalette.STATUS_SUCCESS.legacyCode()
                : BlbxPalette.TEXT_MUTED.legacyCode())
                + translationService.translate(config.broadcastEnabled() ? "common.enabled" : "common.disabled");
        lines.add(RAIL + styleKeyValue(
                translationService.translate("command.status.enabled", Map.of("value", enabledColored))
        ));

        if (platformDisplayName != null) {
            lines.add(RAIL + BlbxPalette.TEXT_MUTED.legacyCode() + "Platform: "
                    + BlbxPalette.BRAND_PRIMARY.legacyCode() + platformDisplayName);
        }

        lines.add(RAIL + styleKeyValue(
                translationService.translate(
                        "command.info.locale",
                        Map.of("locale", adminService.activeLocale().displayName() + " (" + adminService.activeLocale().code() + ")")
                )
        ));

        lines.add(RAIL + styleKeyValue(
                translationService.translate(
                        "command.status.multicast",
                        Map.of(
                                "address", config.multicastAddress(),
                                "port", Integer.toString(config.multicastPort()),
                                "ttl", Integer.toString(config.ttl())
                        )
                )
        ));

        String portDisplay = status.advertisedPort() > 0
                ? Integer.toString(status.advertisedPort())
                : (config.isAutoPort() ? translationService.translate("common.auto") : Integer.toString(config.serverPort()));
        lines.add(RAIL + styleKeyValue(
                translationService.translate("command.status.advertised_port", Map.of("port", portDisplay))
        ));
        lines.add(RAIL + styleKeyValue(
                translationService.translate("command.status.interval", Map.of("interval", Long.toString(config.broadcastIntervalMs())))
        ));
        lines.add(RAIL + styleKeyValue(
                translationService.translate("command.status.configured_interface", Map.of("interface", config.networkInterface()))
        ));

        List<NetworkInterfaceDescriptor> active = status.activeInterfaces();
        String activeSummary = active.isEmpty()
                ? BlbxPalette.TEXT_MUTED.legacyCode() + translationService.translate("common.none")
                : BlbxPalette.BRAND_ACCENT.legacyCode() + formatInterfaceList(active);
        lines.add(RAIL + styleKeyValue(
                translationService.translate(
                        "command.status.active_interfaces",
                        Map.of("count", Integer.toString(active.size()), "interfaces", activeSummary)
                )
        ));

        String statsFormatted = translationService.translate(
                "command.status.stats",
                Map.of(
                        "cycles", BlbxPalette.BRAND_ACCENT.legacyCode() + status.cycles() + BlbxPalette.TEXT_MUTED.legacyCode(),
                        "sent", BlbxPalette.STATUS_SUCCESS.legacyCode() + status.packetsSent() + BlbxPalette.TEXT_MUTED.legacyCode(),
                        "failed", (status.packetsFailed() > 0 ? BlbxPalette.STATUS_ERROR.legacyCode() : BlbxPalette.TEXT_MUTED.legacyCode())
                                + status.packetsFailed() + BlbxPalette.TEXT_MUTED.legacyCode()
                )
        );
        lines.add(RAIL + BlbxPalette.TEXT_MUTED.legacyCode() + statsFormatted);

        if (status.lastError() != null && !status.lastError().isBlank()) {
            lines.add(RAIL + BlbxPalette.STATUS_ERROR.legacyCode() + "✖ "
                    + translationService.translate("command.status.last_error", Map.of("error", status.lastError())));
        }

        lines.add(HEADER_RULE);
        sendAll(sender, lines);
        return new CommandExecutionResult(CommandExecutionResult.Status.SUCCESS, "command.status.title", lines);
    }

    private CompletableFuture<CommandExecutionResult> executeReload(CommandSender sender) {
        return adminService.reloadAll().thenApply(result -> {
            BlbxPalette color;
            String glyph;
            if (!result.success()) {
                color = BlbxPalette.STATUS_ERROR;
                glyph = "✖";
            } else if ("command.reload.success_with_warnings".equals(result.messageKey())) {
                color = BlbxPalette.STATUS_WARNING;
                glyph = "▲";
            } else {
                color = BlbxPalette.STATUS_SUCCESS;
                glyph = "●";
            }
            String message = formatFeedback(color, glyph, result.messageKey(), result.messageArgs());
            sender.sendMessage(message);
            return new CommandExecutionResult(
                    result.success() ? CommandExecutionResult.Status.SUCCESS : CommandExecutionResult.Status.FAILURE,
                    result.messageKey(),
                    List.of(message)
            );
        });
    }

    private CommandExecutionResult executeInfo(CommandSender sender) {
        BroadcasterStatus status = adminService.broadcasterStatus();
        List<String> lines = new ArrayList<>();
        lines.add(sectionHeader(stripBannerDecorators(translationService.translate("command.info.title"))));
        lines.add(RAIL + styleKeyValue(translationService.translate(
                "command.info.version",
                Map.of("name", BlbxIdentity.NAME, "version", adminService.version())
        )));
        lines.add(RAIL + styleKeyValue(translationService.translate("command.info.slogan", Map.of("slogan", BlbxIdentity.SLOGAN))));
        if (platformDisplayName != null) {
            lines.add(RAIL + BlbxPalette.TEXT_MUTED.legacyCode() + "Platform: "
                    + BlbxPalette.BRAND_PRIMARY.legacyCode() + platformDisplayName);
        }
        lines.add(RAIL + styleKeyValue(translationService.translate(
                "command.info.protocol",
                Map.of(
                        "address", LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS,
                        "port", Integer.toString(LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT),
                        "ttl", Integer.toString(LanDiscoveryProtocol.DEFAULT_TTL),
                        "interval", Long.toString(LanDiscoveryProtocol.DEFAULT_INTERVAL_MS)
                )
        )));
        lines.add(RAIL + formatStateLine(
                translationService.translate("command.info.state", Map.of("state", formatStateBadge(status.state())))
        ));
        lines.add(RAIL + styleKeyValue(translationService.translate(
                "command.info.locale",
                Map.of("locale", adminService.activeLocale().displayName() + " (" + adminService.activeLocale().code() + ")")
        )));
        lines.add(RAIL + BlbxPalette.TEXT_MUTED.legacyCode() + "License: " + BlbxPalette.TEXT_PRIMARY.legacyCode() + "GNU GPL v3.0");
        lines.add(HEADER_RULE);
        sendAll(sender, lines);
        return new CommandExecutionResult(CommandExecutionResult.Status.SUCCESS, "command.info.title", lines);
    }

    private CompletableFuture<CommandExecutionResult> executeInterfaces(CommandSender sender) {
        return adminService.inspectInterfaces().thenApply(result -> {
            if (!result.success() || result.value() == null) {
                String errorMsg = formatFeedback(BlbxPalette.STATUS_ERROR, "✖", result.messageKey(), result.messageArgs());
                sender.sendMessage(errorMsg);
                return new CommandExecutionResult(
                        CommandExecutionResult.Status.FAILURE,
                        result.messageKey(),
                        List.of(errorMsg)
                );
            }

            InterfaceDiagnostics diag = result.value();
            List<String> lines = new ArrayList<>();
            lines.add(sectionHeader(stripBannerDecorators(translationService.translate("command.interfaces.title"))));

            if (diag.discovered().isEmpty()) {
                lines.add(RAIL + BlbxPalette.STATUS_WARNING.legacyCode() + "▲ "
                        + translationService.translate("command.interfaces.empty"));
            } else {
                for (NetworkInterfaceDescriptor nic : diag.discovered()) {
                    String tagKey;
                    BlbxPalette tagColor;
                    String glyph;
                    if (diag.selected().contains(nic)) {
                        tagKey = "command.interfaces.tag_selected";
                        tagColor = BlbxPalette.STATUS_SUCCESS;
                        glyph = "●";
                    } else if (diag.excluded().contains(nic)) {
                        tagKey = "command.interfaces.tag_excluded";
                        tagColor = BlbxPalette.STATUS_ERROR;
                        glyph = "✖";
                    } else if (!nic.isMulticastEligible()) {
                        tagKey = "command.interfaces.tag_ineligible";
                        tagColor = BlbxPalette.BRAND_DEEP;
                        glyph = "○";
                    } else {
                        tagKey = "command.interfaces.tag_available";
                        tagColor = BlbxPalette.BRAND_PRIMARY;
                        glyph = "○";
                    }

                    String coloredTag = tagColor.legacyCode() + glyph + " " + translationService.translate(tagKey);
                    String entry = translationService.translate(
                            "command.interfaces.entry",
                            Map.of(
                                    "display", BlbxPalette.TEXT_PRIMARY.legacyCode() + nic.displayName() + BlbxPalette.TEXT_MUTED.legacyCode(),
                                    "name", BlbxPalette.BRAND_PRIMARY.legacyCode() + nic.name() + BlbxPalette.TEXT_MUTED.legacyCode(),
                                    "ipv4", BlbxPalette.BRAND_ACCENT.legacyCode()
                                            + nic.primaryIpv4().orElse(translationService.translate("common.none"))
                                            + BlbxPalette.TEXT_MUTED.legacyCode(),
                                    "tag", coloredTag
                            )
                    );
                    lines.add(RAIL + BlbxPalette.TEXT_MUTED.legacyCode() + entry);
                }
            }

            if (diag.hasSelectionError()) {
                lines.add(RAIL + BlbxPalette.STATUS_WARNING.legacyCode() + "▲ "
                        + translationService.translate("command.interfaces.selection_error", Map.of("error", diag.selectionError())));
            }

            lines.add(HEADER_RULE);
            sendAll(sender, lines);
            return new CommandExecutionResult(CommandExecutionResult.Status.SUCCESS, "command.interfaces.title", lines);
        });
    }

    private CommandExecutionResult invalidUsage(CommandSender sender, String usage) {
        String message = formatFeedback(BlbxPalette.STATUS_ERROR, "✖", "command.invalid_usage", Map.of("usage", usage));
        sender.sendMessage(message);
        return new CommandExecutionResult(
                CommandExecutionResult.Status.INVALID_USAGE,
                "command.invalid_usage",
                List.of(message)
        );
    }

    private String formatFeedback(BlbxPalette color, String glyph, String key, Map<String, ?> args) {
        return BlbxPalette.brandBadge()
                + color.legacyCode() + glyph + " "
                + BlbxPalette.TEXT_PRIMARY.legacyCode()
                + translationService.translate(key, args);
    }

    private static String sectionHeader(String title) {
        return BlbxPalette.BRAND_SECONDARY.legacyCode() + "╭─ "
                + BlbxPalette.BRAND_PRIMARY.legacyCode() + BlbxPalette.LEGACY_BOLD + BlbxIdentity.NAME
                + BlbxPalette.LEGACY_RESET + BlbxPalette.BRAND_DEEP.legacyCode() + " · "
                + BlbxPalette.TEXT_PRIMARY.legacyCode() + title;
    }

    private static String stripBannerDecorators(String rawTitle) {
        if (rawTitle == null) {
            return "";
        }
        String cleaned = rawTitle.replace("=", "").trim();
        return cleaned.isEmpty() ? rawTitle.trim() : cleaned;
    }

    private static String formatStateBadge(BroadcasterState state) {
        return switch (state) {
            case RUNNING -> BlbxPalette.STATUS_SUCCESS.legacyCode() + "● " + state.name();
            case STARTING, STOPPING -> BlbxPalette.STATUS_WARNING.legacyCode() + "▲ " + state.name();
            case FAILED -> BlbxPalette.STATUS_ERROR.legacyCode() + "✖ " + state.name();
            case STOPPED, SHUTDOWN -> BlbxPalette.STATUS_ERROR.legacyCode() + "○ " + state.name();
        };
    }

    private static String formatStateLine(String line) {
        int colon = line.indexOf(':');
        if (colon > 0 && colon < line.length() - 1) {
            return BlbxPalette.TEXT_MUTED.legacyCode() + line.substring(0, colon + 1) + line.substring(colon + 1);
        }
        return BlbxPalette.TEXT_MUTED.legacyCode() + line;
    }

    private static String styleKeyValue(String line) {
        int colon = line.indexOf(':');
        if (colon > 0 && colon < line.length() - 1) {
            String key = line.substring(0, colon + 1);
            String value = line.substring(colon + 1);
            if (value.indexOf('\u00A7') >= 0) {
                return BlbxPalette.TEXT_MUTED.legacyCode() + key + value;
            }
            return BlbxPalette.TEXT_MUTED.legacyCode() + key + BlbxPalette.TEXT_PRIMARY.legacyCode() + value;
        }
        return BlbxPalette.TEXT_MUTED.legacyCode() + line;
    }

    private static void sendAll(CommandSender sender, List<String> lines) {
        for (String line : lines) {
            sender.sendMessage(line);
        }
    }

    private static String formatInterfaceList(List<NetworkInterfaceDescriptor> interfaces) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < interfaces.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            NetworkInterfaceDescriptor nic = interfaces.get(i);
            sb.append(nic.name()).append(" (").append(nic.primaryIpv4().orElse("?")).append(')');
        }
        return sb.toString();
    }

    private static Map<String, SubcommandDefinition> registerSubcommands() {
        Map<String, SubcommandDefinition> map = new LinkedHashMap<>();
        String perm = BlbxIdentity.ADMIN_PERMISSION;
        map.put("help", new SubcommandDefinition("help", perm, "help", "command.help.desc_help"));
        map.put("menu", new SubcommandDefinition("menu", perm, "menu", "command.help.desc_menu"));
        map.put("start", new SubcommandDefinition("start", perm, "start", "command.help.desc_start"));
        map.put("stop", new SubcommandDefinition("stop", perm, "stop", "command.help.desc_stop"));
        map.put("status", new SubcommandDefinition("status", perm, "status", "command.help.desc_status"));
        map.put("reload", new SubcommandDefinition("reload", perm, "reload", "command.help.desc_reload"));
        map.put("info", new SubcommandDefinition("info", perm, "info", "command.help.desc_info"));
        map.put("interfaces", new SubcommandDefinition("interfaces", perm, "interfaces", "command.help.desc_interfaces"));
        return Collections.unmodifiableMap(map);
    }
}
