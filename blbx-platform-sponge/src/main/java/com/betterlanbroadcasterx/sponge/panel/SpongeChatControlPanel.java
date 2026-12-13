package com.betterlanbroadcasterx.sponge.panel;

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
import com.betterlanbroadcasterx.sponge.command.SpongeCommandSender;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.spongepowered.api.command.CommandCause;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Interactive and textual Adventure chat Control Panel for SpongeAPI 10 servers.
 *
 * <p>Uses Sponge's native Kyori Adventure components ({@link ClickEvent}, {@link HoverEvent})
 * combined with a plain-text numbered fallback ({@code /blb menu <n>}), reusing
 * {@link ControlPanelController} and {@link TextControlPanelSessionManager} from {@code blbx-core}.</p>
 */
public final class SpongeChatControlPanel implements ControlPanelOpener {

    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final String platformDescription;
    private final ControlPanelController controller;
    private final TextControlPanelSessionManager sessionManager;
    private final TranslationService translationService;
    private final BlbxLogger logger;

    public SpongeChatControlPanel(
            String platformDescription,
            ControlPanelController controller,
            TextControlPanelSessionManager sessionManager,
            TranslationService translationService,
            BlbxLogger logger
    ) {
        this.platformDescription = (platformDescription == null || platformDescription.isBlank())
                ? "SpongeAPI 10"
                : platformDescription;
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void open(CommandSender sender, ControlPanelSession session, MenuView initialView) {
        if (!(sender instanceof SpongeCommandSender spongeSender)) {
            return;
        }
        Optional<ServerPlayer> playerOpt = spongeSender.player();
        if (playerOpt.isEmpty()) {
            return;
        }
        ServerPlayer player = playerOpt.get();
        if (!spongeSender.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            player.sendMessage(Component.text(prefixed("command.permission_denied"), NamedTextColor.RED));
            return;
        }
        TextControlPanelSessionManager.ActivePanelSession active = sessionManager.openNewSession(
                player.uniqueId(),
                session,
                initialView,
                BlbxIdentity.PRIMARY_COMMAND
        );
        renderViewToPlayer(player, active, initialView);
    }

    public void handleMenuCommand(CommandCause cause, String alias, String[] panelArgs) {
        if (!cause.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            cause.audience().sendMessage(Component.text(prefixed("command.permission_denied"), NamedTextColor.RED));
            return;
        }
        Optional<ServerPlayer> playerOpt = cause.first(ServerPlayer.class);
        if (playerOpt.isEmpty()) {
            cause.audience().sendMessage(Component.text(
                    prefixed("command.menu.unsupported", Map.of("label", alias)),
                    NamedTextColor.YELLOW
            ));
            return;
        }

        ServerPlayer player = playerOpt.get();
        Optional<TextControlPanelSessionManager.ActivePanelSession> sessionOpt =
                sessionManager.getActiveSession(player.uniqueId());
        if (sessionOpt.isEmpty()) {
            player.sendMessage(Component.text(
                    prefixed("menu.settings.cancelled") + " (/" + alias + " menu)",
                    NamedTextColor.YELLOW
            ));
            return;
        }

        TextControlPanelSessionManager.ActivePanelSession active = sessionOpt.get();
        active.updateCommandLabel(alias);

        if (panelArgs == null || panelArgs.length == 0) {
            renderViewToPlayer(player, active, active.currentView());
            return;
        }

        String token = panelArgs[0].trim().toLowerCase(Locale.ROOT);
        switch (token) {
            case "back" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_BACK);
            case "confirm" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_CONFIRM);
            case "save" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_SAVE);
            case "cancel", "cancelar" -> {
                if (active.isAwaitingTextInput()) {
                    active.clearAwaitingTextInput();
                    active.coreSession().clearPendingEdit();
                    player.sendMessage(Component.text(prefixed("menu.settings.cancelled"), NamedTextColor.YELLOW));
                    renderViewToPlayer(player, active, active.currentView());
                } else {
                    invokeSlot(cause, player, active, ControlPanelController.SLOT_CANCEL);
                }
            }
            case "close" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_CLOSE);
            case "prev" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_PREV_PAGE);
            case "next" -> invokeSlot(cause, player, active, ControlPanelController.SLOT_NEXT_PAGE);
            case "refresh" -> controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession())
                    .whenComplete((result, error) -> handleCallback(player, active, result, error));
            case "motd" -> handleMotdCommand(player, active, alias, panelArgs);
            default -> handleIndexedSelection(cause, player, active, alias, token);
        }
    }

    public List<String> suggestMenuArguments(ServerPlayer player, String[] panelArgs) {
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }
        Optional<TextControlPanelSessionManager.ActivePanelSession> sessionOpt =
                sessionManager.getActiveSession(player.uniqueId());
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
        return candidates.stream().filter(c -> c.startsWith(prefix)).toList();
    }

    public void onPlayerDisconnect(UUID playerUuid) {
        sessionManager.remove(playerUuid);
    }

    public void closeAllSessions() {
        sessionManager.clearAll();
    }

    private void handleMotdCommand(
            ServerPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String[] panelArgs
    ) {
        if (panelArgs.length < 2) {
            player.sendMessage(Component.text(
                    prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu motd <new motd>")),
                    NamedTextColor.RED
            ));
            return;
        }
        String rawInput = String.join(" ", Arrays.copyOfRange(panelArgs, 1, panelArgs.length)).trim();
        active.clearAwaitingTextInput();
        active.coreSession().expectTextInput("motd");
        controller.submitTextInput(VERIFIED_ADMIN_SUBJECT, active.coreSession(), rawInput)
                .whenComplete((result, error) -> handleCallback(player, active, result, error));
    }

    private void handleIndexedSelection(
            CommandCause cause,
            ServerPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String token
    ) {
        int index;
        try {
            index = Integer.parseInt(token);
        } catch (NumberFormatException ignored) {
            player.sendMessage(Component.text(
                    prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu <number|back|confirm|save|cancel|close|motd>")),
                    NamedTextColor.RED
            ));
            return;
        }
        MenuEntry entry = active.indexedEntries().get(index);
        if (entry == null) {
            player.sendMessage(Component.text(
                    prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu <1.." + active.indexedEntries().size() + ">")),
                    NamedTextColor.RED
            ));
            return;
        }
        invokeSlot(cause, player, active, entry.slot());
    }

    private void invokeSlot(
            CommandCause cause,
            ServerPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            int slot
    ) {
        if (!cause.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(player.uniqueId());
            player.sendMessage(Component.text(prefixed("command.permission_denied"), NamedTextColor.RED));
            return;
        }
        controller.handleClick(VERIFIED_ADMIN_SUBJECT, active.coreSession(), active.currentView(), slot)
                .whenComplete((result, error) -> handleCallback(player, active, result, error));
    }

    private void handleCallback(
            ServerPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuInteractionResult result,
            Throwable error
    ) {
        if (error != null) {
            logger.error("Error handling Sponge Control Panel interaction for " + player.name() + ".", error);
            return;
        }
        if (result == null) {
            return;
        }
        if (!result.allowed()) {
            sessionManager.remove(player.uniqueId());
            if (result.feedbackMessage() != null) {
                player.sendMessage(Component.text(
                        translationService.translate("prefix") + result.feedbackMessage(),
                        NamedTextColor.RED
                ));
            }
            return;
        }
        if (result.shouldClose()) {
            sessionManager.remove(player.uniqueId());
            player.sendMessage(Component.text(
                    translationService.translate("prefix") + translationService.translate("menu.navigation.close"),
                    NamedTextColor.YELLOW
            ));
            return;
        }
        if (result.requestsTextInput()) {
            sessionManager.markAwaitingTextInput(active);
            String label = active.commandLabel();
            player.sendMessage(Component.text(
                    translationService.translate("prefix") + result.textInputPrompt(),
                    NamedTextColor.GOLD
            ));
            Component hint = Component.text(
                    " -> /" + label + " menu motd <text>  |  /" + label + " menu cancel",
                    NamedTextColor.AQUA
            ).clickEvent(ClickEvent.suggestCommand("/" + label + " menu motd "));
            player.sendMessage(hint);
            return;
        }
        if (result.feedbackMessage() != null && !result.feedbackMessage().isBlank()) {
            player.sendMessage(Component.text(
                    translationService.translate("prefix") + result.feedbackMessage(),
                    NamedTextColor.GREEN
            ));
        }
        if (result.updatedView() != null) {
            active.updateView(result.updatedView());
            renderViewToPlayer(player, active, result.updatedView());
        }
    }

    private void renderViewToPlayer(
            ServerPlayer player,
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
                String cmd = "/" + label + " menu " + index;
                String hover = loreLines.isEmpty() ? cmd : String.join("\n", loreLines) + "\n› " + cmd;
                line = line
                        .clickEvent(ClickEvent.runCommand(cmd))
                        .hoverEvent(HoverEvent.showText(Component.text(hover, color(BlbxPalette.TEXT_MUTED))));
            }
            player.sendMessage(line);

            for (String loreLine : loreLines) {
                player.sendMessage(formatIndentedLore(loreLine));
            }
        }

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

    private static TextColor color(BlbxPalette palette) {
        return TextColor.color(palette.rgb());
    }

    private List<String> enrichLoreIfNeeded(MenuSection section, MenuEntry entry) {
        if (section == MenuSection.INFORMATION && "info.about".equals(entry.id())) {
            List<String> enriched = new ArrayList<>(entry.lore());
            enriched.add("Platform: " + platformDescription);
            enriched.add("Java: " + System.getProperty("java.version", "unknown"));
            return List.copyOf(enriched);
        }
        return entry.lore();
    }

    private String prefixed(String key) {
        return translationService.translate("prefix") + translationService.translate(key);
    }

    private String prefixed(String key, Map<String, String> args) {
        return translationService.translate("prefix") + translationService.translate(key, args);
    }
}
