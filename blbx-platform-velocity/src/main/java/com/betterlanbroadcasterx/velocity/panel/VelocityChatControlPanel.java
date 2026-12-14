package com.betterlanbroadcasterx.velocity.panel;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.CommandSender;
import com.betterlanbroadcasterx.core.command.ControlPanelOpener;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuActionType;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuInteractionResult;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import com.betterlanbroadcasterx.core.ui.ControlPanelStyle;
import com.betterlanbroadcasterx.velocity.command.VelocityCommandSender;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Textual and interactive Adventure chat Control Panel for Velocity proxies.
 *
 * <p>Reuses {@link ControlPanelController}, {@link ControlPanelSession}, {@link MenuView},
 * {@link MenuEntry}, and {@link com.betterlanbroadcasterx.core.menu.PendingConfigEdit} without any
 * Bukkit dependency. Every actionable option renders both an interactive {@link ClickEvent} button
 * and a clear plain-text numbered fallback ({@code /blb menu <n>}) so players on any client version
 * can navigate, confirm/cancel critical edits, and update MOTD safely without relying on signed-chat
 * interception.</p>
 */
public final class VelocityChatControlPanel implements ControlPanelOpener {

    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final ProxyServer proxyServer;
    private final ControlPanelController controller;
    private final TextControlPanelSessionManager sessionManager;
    private final TranslationService translationService;
    private final BlbxLogger logger;

    public VelocityChatControlPanel(
            ProxyServer proxyServer,
            ControlPanelController controller,
            TextControlPanelSessionManager sessionManager,
            TranslationService translationService,
            BlbxLogger logger
    ) {
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer must not be null");
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void open(CommandSender sender, ControlPanelSession session, MenuView initialView) {
        if (!(sender instanceof VelocityCommandSender velocitySender)
                || !(velocitySender.velocitySource() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖", translationService.translate("command.permission_denied"));
            return;
        }
        TextControlPanelSessionManager.ActivePanelSession active = sessionManager.openNewSession(
                player.getUniqueId(),
                session,
                initialView,
                BlbxIdentity.PRIMARY_COMMAND
        );
        renderViewToPlayer(player, active, initialView);
    }

    /**
     * Handles {@code /<alias> menu <action...>} commands for an active player panel session.
     */
    public void handleMenuCommand(CommandSource source, String alias, String[] panelArgs) {
        if (!source.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sendStyledFeedback(source, BlbxPalette.STATUS_ERROR, "✖", translationService.translate("command.permission_denied"));
            return;
        }
        if (!(source instanceof Player player)) {
            sendStyledFeedback(source, BlbxPalette.STATUS_WARNING, "▲",
                    translationService.translate("command.menu.unsupported", Map.of("label", alias)));
            return;
        }

        Optional<TextControlPanelSessionManager.ActivePanelSession> sessionOpt =
                sessionManager.getActiveSession(player.getUniqueId());
        if (sessionOpt.isEmpty()) {
            sendStyledFeedback(player, BlbxPalette.STATUS_WARNING, "▲",
                    translationService.translate("menu.settings.cancelled") + " (/" + alias + " menu)");
            return;
        }

        TextControlPanelSessionManager.ActivePanelSession active = sessionOpt.get();
        active.updateCommandLabel(alias);

        if (panelArgs == null || panelArgs.length == 0) {
            renderViewToPlayer(player, active, active.currentView());
            return;
        }

        String actionToken = panelArgs[0].trim().toLowerCase(Locale.ROOT);
        switch (actionToken) {
            case "back" -> invokeSlotAction(player, active, ControlPanelController.SLOT_BACK);
            case "confirm" -> invokeSlotAction(player, active, ControlPanelController.SLOT_CONFIRM);
            case "save" -> invokeSlotAction(player, active, ControlPanelController.SLOT_SAVE);
            case "cancel", "cancelar" -> {
                if (active.isAwaitingTextInput()) {
                    active.clearAwaitingTextInput();
                    active.coreSession().clearPendingEdit();
                    sendStyledFeedback(player, BlbxPalette.STATUS_WARNING, "▲", translationService.translate("menu.settings.cancelled"));
                    renderViewToPlayer(player, active, active.currentView());
                } else {
                    invokeSlotAction(player, active, ControlPanelController.SLOT_CANCEL);
                }
            }
            case "close" -> invokeSlotAction(player, active, ControlPanelController.SLOT_CLOSE);
            case "prev" -> invokeSlotAction(player, active, ControlPanelController.SLOT_PREV_PAGE);
            case "next" -> invokeSlotAction(player, active, ControlPanelController.SLOT_NEXT_PAGE);
            case "refresh" -> controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession())
                    .whenComplete((result, error) -> handleControllerCallback(player, active, result, error));
            case "motd" -> handleMotdCommand(player, active, alias, panelArgs);
            default -> handleIndexedSelection(player, active, alias, actionToken);
        }
    }

    /**
     * Non-blocking tab-completion suggestions for {@code /blb menu <...>}.
     */
    public List<String> suggestMenuArguments(Player player, String[] panelArgs) {
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }
        Optional<TextControlPanelSessionManager.ActivePanelSession> sessionOpt =
                sessionManager.getActiveSession(player.getUniqueId());
        if (sessionOpt.isEmpty() || panelArgs.length != 1) {
            return List.of();
        }

        TextControlPanelSessionManager.ActivePanelSession active = sessionOpt.get();
        String prefix = panelArgs[0].toLowerCase(Locale.ROOT);
        List<String> candidates = new ArrayList<>();
        for (Map.Entry<Integer, MenuEntry> entry : active.indexedEntries().entrySet()) {
            if (entry.getValue().enabled() && entry.getValue().action().type() != MenuActionType.NONE) {
                candidates.add(Integer.toString(entry.getKey()));
            }
        }
        candidates.add("back");
        candidates.add("confirm");
        candidates.add("save");
        candidates.add("cancel");
        candidates.add("close");
        candidates.add("refresh");
        if (active.currentView().section() == MenuSection.MOTD_SETTINGS || active.isAwaitingTextInput()) {
            candidates.add("motd");
        }

        List<String> matches = new ArrayList<>();
        for (String candidate : candidates) {
            if (candidate.startsWith(prefix)) {
                matches.add(candidate);
            }
        }
        return List.copyOf(matches);
    }

    @Subscribe
    public void onPlayerDisconnect(DisconnectEvent event) {
        if (event != null && event.getPlayer() != null) {
            sessionManager.remove(event.getPlayer().getUniqueId());
        }
    }

    public void closeAllSessions() {
        sessionManager.clearAll();
    }

    private void handleMotdCommand(
            Player player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String[] panelArgs
    ) {
        if (panelArgs.length < 2) {
            sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖",
                    translationService.translate("command.invalid_usage", Map.of("usage", "/" + alias + " menu motd <new motd>")));
            return;
        }
        String rawInput = String.join(" ", Arrays.copyOfRange(panelArgs, 1, panelArgs.length)).trim();
        active.clearAwaitingTextInput();
        active.coreSession().expectTextInput("motd");
        controller.submitTextInput(VERIFIED_ADMIN_SUBJECT, active.coreSession(), rawInput)
                .whenComplete((result, error) -> handleControllerCallback(player, active, result, error));
    }

    private void handleIndexedSelection(
            Player player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String token
    ) {
        int index;
        try {
            index = Integer.parseInt(token);
        } catch (NumberFormatException ignored) {
            sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖",
                    translationService.translate("command.invalid_usage",
                            Map.of("usage", "/" + alias + " menu <number|back|confirm|save|cancel|close|motd>")));
            return;
        }

        MenuEntry entry = active.indexedEntries().get(index);
        if (entry == null) {
            sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖",
                    translationService.translate("command.invalid_usage",
                            Map.of("usage", "/" + alias + " menu <1.." + active.indexedEntries().size() + ">")));
            return;
        }
        invokeSlotAction(player, active, entry.slot());
    }

    private void invokeSlotAction(Player player, TextControlPanelSessionManager.ActivePanelSession active, int slot) {
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(player.getUniqueId());
            sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖", translationService.translate("command.permission_denied"));
            return;
        }
        controller.handleClick(VERIFIED_ADMIN_SUBJECT, active.coreSession(), active.currentView(), slot)
                .whenComplete((result, error) -> handleControllerCallback(player, active, result, error));
    }

    private void handleControllerCallback(
            Player player,
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuInteractionResult result,
            Throwable error
    ) {
        if (error != null) {
            logger.error("Error handling Velocity Control Panel interaction for " + player.getUsername() + ".", error);
            return;
        }
        if (result == null) {
            return;
        }
        if (!result.allowed()) {
            sessionManager.remove(player.getUniqueId());
            if (result.feedbackMessage() != null) {
                sendStyledFeedback(player, BlbxPalette.STATUS_ERROR, "✖", result.feedbackMessage());
            }
            return;
        }
        if (result.shouldClose()) {
            sessionManager.remove(player.getUniqueId());
            sendStyledFeedback(player, BlbxPalette.TEXT_MUTED, "●", translationService.translate("menu.navigation.close"));
            return;
        }
        if (result.requestsTextInput()) {
            sessionManager.markAwaitingTextInput(active);
            String label = active.commandLabel();
            sendStyledFeedback(player, BlbxPalette.BRAND_PRIMARY, "✎", result.textInputPrompt());
            Component hint = Component.text("   › ", color(BlbxPalette.BRAND_SECONDARY))
                    .append(Component.text("/" + label + " menu motd <text>", color(BlbxPalette.BRAND_PRIMARY))
                            .clickEvent(ClickEvent.suggestCommand("/" + label + " menu motd ")))
                    .append(Component.text("  ·  ", color(BlbxPalette.BRAND_DEEP)))
                    .append(Component.text("/" + label + " menu cancel", color(BlbxPalette.STATUS_ERROR))
                            .clickEvent(ClickEvent.runCommand("/" + label + " menu cancel")));
            player.sendMessage(hint);
            return;
        }
        if (result.feedbackMessage() != null && !result.feedbackMessage().isBlank()) {
            sendStyledFeedback(player, BlbxPalette.STATUS_SUCCESS, "●", result.feedbackMessage());
        }
        if (result.updatedView() != null) {
            active.updateView(result.updatedView());
            renderViewToPlayer(player, active, result.updatedView());
        }
    }

    private void renderViewToPlayer(
            Player player,
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuView view
    ) {
        String label = active.commandLabel();
        Component header = Component.text("╭─ ", color(BlbxPalette.BRAND_SECONDARY))
                .append(Component.text(BlbxIdentity.NAME, color(BlbxPalette.BRAND_PRIMARY), TextDecoration.BOLD))
                .append(Component.text(" · ", color(BlbxPalette.BRAND_DEEP)))
                .append(Component.text(view.title(), color(BlbxPalette.TEXT_PRIMARY)));
        player.sendMessage(header);

        for (Map.Entry<Integer, MenuEntry> item : active.indexedEntries().entrySet()) {
            int index = item.getKey();
            MenuEntry entry = item.getValue();
            List<String> loreLines = enrichLoreIfNeeded(view.section(), entry);
            boolean actionable = entry.enabled() && entry.action().type() != MenuActionType.NONE;

            BlbxPalette titlePalette = ControlPanelStyle.resolveTitleColor(entry);
            String indicator = ControlPanelStyle.resolveIndicator(entry);

            Component line = Component.text("│ ", color(BlbxPalette.BRAND_SECONDARY))
                    .append(Component.text("[" + index + "] ", color(actionable ? BlbxPalette.BRAND_PRIMARY : BlbxPalette.BRAND_DEEP)))
                    .append(Component.text(indicator + entry.title(), color(titlePalette))
                            .decoration(TextDecoration.BOLD, entry.highlighted()));

            if (actionable) {
                String command = "/" + label + " menu " + index;
                String hoverText = loreLines.isEmpty()
                        ? command
                        : String.join("\n", loreLines) + "\n› " + command;
                line = line
                        .clickEvent(ClickEvent.runCommand(command))
                        .hoverEvent(HoverEvent.showText(Component.text(hoverText, color(BlbxPalette.TEXT_MUTED))));
            }
            player.sendMessage(line);

            for (String loreLine : loreLines) {
                player.sendMessage(formatIndentedLore(loreLine));
            }
        }

        // Plain-text fallback footer usable on every Minecraft client version
        Component footer = Component.text("╰─ ", color(BlbxPalette.BRAND_SECONDARY))
                .append(Component.text(
                        "Use /" + label + " menu <number> | back | confirm | save | cancel | close",
                        color(BlbxPalette.TEXT_MUTED)
                ));
        player.sendMessage(footer);
    }

    private static Component formatIndentedLore(String loreLine) {
        Component prefix = Component.text("│    ", color(BlbxPalette.BRAND_SECONDARY));
        if (loreLine.indexOf('\u00A7') >= 0) {
            return prefix.append(LegacyComponentSerializer.legacySection().deserialize(loreLine));
        }
        int colon = loreLine.indexOf(':');
        if (colon > 0 && colon < loreLine.length() - 1) {
            return prefix
                    .append(Component.text(loreLine.substring(0, colon + 1), color(BlbxPalette.TEXT_MUTED)))
                    .append(Component.text(loreLine.substring(colon + 1), color(BlbxPalette.TEXT_PRIMARY)));
        }
        return prefix.append(Component.text(loreLine, color(BlbxPalette.TEXT_MUTED)));
    }

    private static void sendStyledFeedback(CommandSource recipient, BlbxPalette accent, String glyph, String text) {
        String formatted = BlbxPalette.brandBadge() + accent.legacyCode() + glyph + " "
                + BlbxPalette.TEXT_PRIMARY.legacyCode() + text;
        recipient.sendMessage(LegacyComponentSerializer.legacySection().deserialize(formatted));
    }

    private static TextColor color(BlbxPalette palette) {
        return TextColor.color(palette.rgb());
    }

    private List<String> enrichLoreIfNeeded(MenuSection section, MenuEntry entry) {
        if (section == MenuSection.INFORMATION && "info.about".equals(entry.id())) {
            List<String> enriched = new ArrayList<>(entry.lore());
            enriched.add("Platform: Velocity");
            enriched.add("Proxy: " + safeProxyVersion());
            enriched.add("Java: " + System.getProperty("java.version", "unknown"));
            return List.copyOf(enriched);
        }
        return entry.lore();
    }

    private String safeProxyVersion() {
        if (proxyServer.getVersion() == null) {
            return "Velocity";
        }
        String name = proxyServer.getVersion().getName();
        String version = proxyServer.getVersion().getVersion();
        if (name != null && version != null) {
            return name + " " + version;
        }
        return version != null ? version : "Velocity";
    }
}
