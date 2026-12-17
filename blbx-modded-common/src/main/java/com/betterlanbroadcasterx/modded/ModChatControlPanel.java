package com.betterlanbroadcasterx.modded;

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
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager.ActivePanelSession;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import com.betterlanbroadcasterx.core.ui.ControlPanelStyle;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Clickable chat Control Panel for mod loaders.
 *
 * <p>Every option can be clicked or typed as {@code /blb menu <n>}, so players do not need the mod.</p>
 */
final class ModChatControlPanel implements ControlPanelOpener {

    private static final String RAIL = BlbxPalette.BRAND_SECONDARY.legacyCode() + "│ ";
    private static final List<String> ACTIONS = List.of("back", "confirm", "save", "cancel", "close", "refresh");

    private final String platformDescription;
    private final ControlPanelController controller;
    private final TextControlPanelSessionManager sessions;
    private final TranslationService translations;
    private final Executor serverThread;
    private final BlbxLogger logger;

    ModChatControlPanel(
            String platformDescription,
            ControlPanelController controller,
            TextControlPanelSessionManager sessions,
            TranslationService translations,
            Executor serverThread,
            BlbxLogger logger
    ) {
        this.platformDescription = Objects.requireNonNull(platformDescription, "platformDescription must not be null");
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        this.sessions = Objects.requireNonNull(sessions, "sessions must not be null");
        this.translations = Objects.requireNonNull(translations, "translations must not be null");
        this.serverThread = Objects.requireNonNull(serverThread, "serverThread must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void open(CommandSender sender, ControlPanelSession session, MenuView initialView) {
        if (sender instanceof ModCommandSender modSender && modSender.player() != null) {
            ServerPlayer player = modSender.player();
            render(player, sessions.openNewSession(
                    player.getUUID(), session, initialView, BlbxIdentity.PRIMARY_COMMAND
            ));
        }
    }

    /**
     * Handles {@code /<label> menu <action...>}. Only call this for administrators.
     */
    void handleAction(ModCommandSender sender, String label, String[] arguments) {
        ServerPlayer player = sender.player();
        if (player == null) {
            sender.sendMessage(feedback(BlbxPalette.STATUS_WARNING, "▲",
                    translations.translate("command.menu.unsupported", Map.of("label", label))));
            return;
        }
        Optional<ActivePanelSession> session = sessions.getActiveSession(player.getUUID());
        if (session.isEmpty()) {
            send(player, feedback(BlbxPalette.STATUS_WARNING, "▲",
                    translations.translate("menu.settings.cancelled") + " (/" + label + " menu)"));
            return;
        }

        ActivePanelSession active = session.get();
        active.updateCommandLabel(label);
        String action = arguments[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "back" -> click(sender, active, ControlPanelController.SLOT_BACK);
            case "confirm" -> click(sender, active, ControlPanelController.SLOT_CONFIRM);
            case "save" -> click(sender, active, ControlPanelController.SLOT_SAVE);
            case "cancel" -> cancel(sender, active);
            case "close" -> click(sender, active, ControlPanelController.SLOT_CLOSE);
            case "prev" -> click(sender, active, ControlPanelController.SLOT_PREV_PAGE);
            case "next" -> click(sender, active, ControlPanelController.SLOT_NEXT_PAGE);
            case "refresh" -> controller.render(sender, active.coreSession())
                    .whenComplete((result, error) -> show(player, active, result, error));
            case "motd" -> submitMotd(sender, active, label, arguments);
            default -> select(sender, active, label, action);
        }
    }

    void onPlayerDisconnect(UUID playerId) {
        sessions.remove(playerId);
    }

    void closeAllSessions() {
        sessions.clearAll();
    }

    private void cancel(ModCommandSender sender, ActivePanelSession active) {
        if (!active.isAwaitingTextInput()) {
            click(sender, active, ControlPanelController.SLOT_CANCEL);
            return;
        }
        active.clearAwaitingTextInput();
        active.coreSession().clearPendingEdit();
        send(sender.player(), feedback(BlbxPalette.STATUS_WARNING, "▲", translations.translate("menu.settings.cancelled")));
        render(sender.player(), active);
    }

    private void submitMotd(ModCommandSender sender, ActivePanelSession active, String label, String[] arguments) {
        if (arguments.length < 2) {
            sendInvalidUsage(sender.player(), "/" + label + " menu motd <text>");
            return;
        }
        String motd = String.join(" ", Arrays.copyOfRange(arguments, 1, arguments.length));
        active.clearAwaitingTextInput();
        active.coreSession().expectTextInput("motd");
        ServerPlayer player = sender.player();
        controller.submitTextInput(sender, active.coreSession(), motd)
                .whenComplete((result, error) -> show(player, active, result, error));
    }

    private void select(ModCommandSender sender, ActivePanelSession active, String label, String token) {
        MenuEntry entry = null;
        try {
            entry = active.indexedEntries().get(Integer.parseInt(token));
        } catch (NumberFormatException ignored) {
            // Reported below together with out-of-range numbers.
        }
        if (entry == null) {
            sendInvalidUsage(sender.player(), "/" + label + " menu <1.." + active.indexedEntries().size() + "|"
                    + String.join("|", ACTIONS) + ">");
            return;
        }
        click(sender, active, entry.slot());
    }

    private void click(ModCommandSender sender, ActivePanelSession active, int slot) {
        ServerPlayer player = sender.player();
        controller.handleClick(sender, active.coreSession(), active.currentView(), slot)
                .whenComplete((result, error) -> show(player, active, result, error));
    }

    private void show(ServerPlayer player, ActivePanelSession active, MenuInteractionResult result, Throwable error) {
        if (error != null) {
            logger.error("Error handling Control Panel interaction for " + player.getScoreboardName() + ".", error);
            return;
        }
        if (!result.allowed()) {
            sessions.remove(player.getUUID());
            if (result.feedbackMessage() != null) {
                send(player, feedback(BlbxPalette.STATUS_ERROR, "✖", result.feedbackMessage()));
            }
            return;
        }
        if (result.shouldClose()) {
            sessions.remove(player.getUUID());
            send(player, feedback(BlbxPalette.TEXT_MUTED, "●", translations.translate("menu.navigation.close")));
            return;
        }
        if (result.requestsTextInput()) {
            sessions.markAwaitingTextInput(active);
            String command = "/" + active.commandLabel() + " menu ";
            send(player, feedback(BlbxPalette.BRAND_PRIMARY, "✎", result.textInputPrompt()));
            send(player, Component.literal(BlbxPalette.BRAND_SECONDARY.legacyCode() + "   › ")
                    .append(ModText.suggestCommand(
                            BlbxPalette.BRAND_PRIMARY.legacyCode() + command + "motd <text>", command + "motd "))
                    .append(Component.literal(BlbxPalette.BRAND_DEEP.legacyCode() + "  ·  "))
                    .append(ModText.runCommand(
                            BlbxPalette.STATUS_ERROR.legacyCode() + command + "cancel", command + "cancel")));
            return;
        }
        if (result.feedbackMessage() != null && !result.feedbackMessage().isBlank()) {
            send(player, feedback(BlbxPalette.STATUS_SUCCESS, "●", result.feedbackMessage()));
        }
        if (result.updatedView() != null) {
            active.updateView(result.updatedView());
            render(player, active);
        }
    }

    private void render(ServerPlayer player, ActivePanelSession active) {
        MenuView view = active.currentView();
        String command = "/" + active.commandLabel() + " menu ";
        send(player, BlbxPalette.BRAND_SECONDARY.legacyCode() + "╭─ "
                + BlbxPalette.BRAND_PRIMARY.legacyCode() + BlbxPalette.LEGACY_BOLD + BlbxIdentity.NAME
                + BlbxPalette.LEGACY_RESET + BlbxPalette.BRAND_DEEP.legacyCode() + " · "
                + BlbxPalette.TEXT_PRIMARY.legacyCode() + view.title());

        active.indexedEntries().forEach((index, entry) -> {
            boolean actionable = isActionable(entry);
            String line = RAIL
                    + (actionable ? BlbxPalette.BRAND_PRIMARY : BlbxPalette.BRAND_DEEP).legacyCode() + "[" + index + "] "
                    + ControlPanelStyle.resolveTitleColor(entry).legacyCode()
                    + (entry.highlighted() ? BlbxPalette.LEGACY_BOLD : "")
                    + ControlPanelStyle.resolveIndicator(entry) + entry.title();
            send(player, actionable ? ModText.runCommand(line, command + index) : Component.literal(line));
            for (String detail : details(view.section(), entry)) {
                send(player, RAIL + "   " + ControlPanelStyle.formatLoreLineLegacy(detail));
            }
        });

        send(player, BlbxPalette.BRAND_SECONDARY.legacyCode() + "╰─ " + BlbxPalette.TEXT_MUTED.legacyCode()
                + command + "<number> | back | confirm | save | cancel | close");
    }

    private List<String> details(MenuSection section, MenuEntry entry) {
        if (section != MenuSection.INFORMATION || !"info.about".equals(entry.id())) {
            return entry.lore();
        }
        List<String> details = new ArrayList<>(entry.lore());
        details.add("Platform: " + platformDescription);
        details.add("Java: " + System.getProperty("java.version", "unknown"));
        return details;
    }

    private static boolean isActionable(MenuEntry entry) {
        return entry.enabled() && entry.action().type() != MenuActionType.NONE;
    }

    private void sendInvalidUsage(ServerPlayer player, String usage) {
        send(player, feedback(BlbxPalette.STATUS_ERROR, "✖",
                translations.translate("command.invalid_usage", Map.of("usage", usage))));
    }

    private static String feedback(BlbxPalette accent, String glyph, String text) {
        return BlbxPalette.brandBadge() + accent.legacyCode() + glyph + " "
                + BlbxPalette.TEXT_PRIMARY.legacyCode() + text;
    }

    private void send(ServerPlayer player, String text) {
        send(player, Component.literal(text));
    }

    private void send(ServerPlayer player, Component message) {
        serverThread.execute(() -> player.sendSystemMessage(message));
    }
}
