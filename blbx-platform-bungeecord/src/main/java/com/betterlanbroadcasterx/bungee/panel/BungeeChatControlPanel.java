package com.betterlanbroadcasterx.bungee.panel;

import com.betterlanbroadcasterx.bungee.command.BungeeCommandSender;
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
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Interactive and plain-text chat Control Panel for BungeeCord and Waterfall proxies.
 *
 * <p>Reuses {@link ControlPanelController} and {@link TextControlPanelSessionManager} from
 * {@code blbx-core}, rendering native BungeeCord clickable {@link TextComponent}s alongside a
 * numbered plain-text fallback ({@code /blb menu <n>}). Never advertises a Bukkit inventory GUI.</p>
 */
public final class BungeeChatControlPanel implements ControlPanelOpener, Listener {

    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final ProxyServer proxyServer;
    private final ControlPanelController controller;
    private final TextControlPanelSessionManager sessionManager;
    private final TranslationService translationService;
    private final BlbxLogger logger;

    public BungeeChatControlPanel(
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
        if (!(sender instanceof BungeeCommandSender bungeeSender)
                || !(bungeeSender.bungeeSender() instanceof ProxiedPlayer player)) {
            return;
        }
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sendColored(player, prefixed("command.permission_denied"), ChatColor.RED);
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

    public void handleMenuCommand(net.md_5.bungee.api.CommandSender source, String alias, String[] panelArgs) {
        if (!source.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sendColored(source, prefixed("command.permission_denied"), ChatColor.RED);
            return;
        }
        if (!(source instanceof ProxiedPlayer player)) {
            sendColored(source, prefixed("command.menu.unsupported", Map.of("label", alias)), ChatColor.YELLOW);
            return;
        }

        Optional<TextControlPanelSessionManager.ActivePanelSession> sessionOpt =
                sessionManager.getActiveSession(player.getUniqueId());
        if (sessionOpt.isEmpty()) {
            sendColored(player, prefixed("menu.settings.cancelled") + " (/" + alias + " menu)", ChatColor.YELLOW);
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
            case "back" -> invokeSlot(player, active, ControlPanelController.SLOT_BACK);
            case "confirm" -> invokeSlot(player, active, ControlPanelController.SLOT_CONFIRM);
            case "save" -> invokeSlot(player, active, ControlPanelController.SLOT_SAVE);
            case "cancel", "cancelar" -> {
                if (active.isAwaitingTextInput()) {
                    active.clearAwaitingTextInput();
                    active.coreSession().clearPendingEdit();
                    sendColored(player, prefixed("menu.settings.cancelled"), ChatColor.YELLOW);
                    renderViewToPlayer(player, active, active.currentView());
                } else {
                    invokeSlot(player, active, ControlPanelController.SLOT_CANCEL);
                }
            }
            case "close" -> invokeSlot(player, active, ControlPanelController.SLOT_CLOSE);
            case "prev" -> invokeSlot(player, active, ControlPanelController.SLOT_PREV_PAGE);
            case "next" -> invokeSlot(player, active, ControlPanelController.SLOT_NEXT_PAGE);
            case "refresh" -> controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession())
                    .whenComplete((result, error) -> handleCallback(player, active, result, error));
            case "motd" -> handleMotdCommand(player, active, alias, panelArgs);
            default -> handleIndexedSelection(player, active, alias, token);
        }
    }

    public List<String> suggestMenuArguments(ProxiedPlayer player, String[] panelArgs) {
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
        return candidates.stream().filter(c -> c.startsWith(prefix)).toList();
    }

    @EventHandler
    public void onPlayerDisconnect(PlayerDisconnectEvent event) {
        if (event != null && event.getPlayer() != null) {
            sessionManager.remove(event.getPlayer().getUniqueId());
        }
    }

    public void closeAllSessions() {
        sessionManager.clearAll();
    }

    private void handleMotdCommand(
            ProxiedPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String[] panelArgs
    ) {
        if (panelArgs.length < 2) {
            sendColored(player, prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu motd <new motd>")), ChatColor.RED);
            return;
        }
        String rawInput = String.join(" ", Arrays.copyOfRange(panelArgs, 1, panelArgs.length)).trim();
        active.clearAwaitingTextInput();
        active.coreSession().expectTextInput("motd");
        controller.submitTextInput(VERIFIED_ADMIN_SUBJECT, active.coreSession(), rawInput)
                .whenComplete((result, error) -> handleCallback(player, active, result, error));
    }

    private void handleIndexedSelection(
            ProxiedPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            String alias,
            String token
    ) {
        int index;
        try {
            index = Integer.parseInt(token);
        } catch (NumberFormatException ignored) {
            sendColored(player, prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu <number|back|confirm|save|cancel|close|motd>")), ChatColor.RED);
            return;
        }
        MenuEntry entry = active.indexedEntries().get(index);
        if (entry == null) {
            sendColored(player, prefixed("command.invalid_usage", Map.of("usage", "/" + alias + " menu <1.." + active.indexedEntries().size() + ">")), ChatColor.RED);
            return;
        }
        invokeSlot(player, active, entry.slot());
    }

    private void invokeSlot(ProxiedPlayer player, TextControlPanelSessionManager.ActivePanelSession active, int slot) {
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(player.getUniqueId());
            sendColored(player, prefixed("command.permission_denied"), ChatColor.RED);
            return;
        }
        controller.handleClick(VERIFIED_ADMIN_SUBJECT, active.coreSession(), active.currentView(), slot)
                .whenComplete((result, error) -> handleCallback(player, active, result, error));
    }

    private void handleCallback(
            ProxiedPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuInteractionResult result,
            Throwable error
    ) {
        if (error != null) {
            logger.error("Error handling BungeeCord Control Panel interaction for " + player.getName() + ".", error);
            return;
        }
        if (result == null) {
            return;
        }
        if (!result.allowed()) {
            sessionManager.remove(player.getUniqueId());
            if (result.feedbackMessage() != null) {
                sendColored(player, translationService.translate("prefix") + result.feedbackMessage(), ChatColor.RED);
            }
            return;
        }
        if (result.shouldClose()) {
            sessionManager.remove(player.getUniqueId());
            sendColored(player, translationService.translate("prefix") + translationService.translate("menu.navigation.close"), ChatColor.YELLOW);
            return;
        }
        if (result.requestsTextInput()) {
            sessionManager.markAwaitingTextInput(active);
            String label = active.commandLabel();
            sendColored(player, translationService.translate("prefix") + result.textInputPrompt(), ChatColor.GOLD);
            TextComponent hint = new TextComponent(" -> /" + label + " menu motd <text>  |  /" + label + " menu cancel");
            hint.setColor(ChatColor.AQUA);
            hint.setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/" + label + " menu motd "));
            player.sendMessage(hint);
            return;
        }
        if (result.feedbackMessage() != null && !result.feedbackMessage().isBlank()) {
            sendColored(player, translationService.translate("prefix") + result.feedbackMessage(), ChatColor.GREEN);
        }
        if (result.updatedView() != null) {
            active.updateView(result.updatedView());
            renderViewToPlayer(player, active, result.updatedView());
        }
    }

    private void renderViewToPlayer(
            ProxiedPlayer player,
            TextControlPanelSessionManager.ActivePanelSession active,
            MenuView view
    ) {
        String label = active.commandLabel();
        player.sendMessage(TextComponent.fromLegacy(
                BlbxPalette.BRAND_SECONDARY.legacyCode() + "╭─ "
                        + BlbxPalette.BRAND_PRIMARY.legacyCode() + BlbxPalette.LEGACY_BOLD + BlbxIdentity.NAME
                        + BlbxPalette.LEGACY_RESET + BlbxPalette.BRAND_DEEP.legacyCode() + " · "
                        + BlbxPalette.TEXT_PRIMARY.legacyCode() + view.title()
        ));

        for (Map.Entry<Integer, MenuEntry> item : active.indexedEntries().entrySet()) {
            int index = item.getKey();
            MenuEntry entry = item.getValue();
            List<String> loreLines = enrichLoreIfNeeded(view.section(), entry);
            boolean actionable = entry.enabled() && entry.action().type() != MenuActionType.NONE;

            BlbxPalette titlePalette = ControlPanelStyle.resolveTitleColor(entry);
            String indicator = ControlPanelStyle.resolveIndicator(entry);

            TextComponent rail = new TextComponent("│ ");
            rail.setColor(ChatColor.DARK_AQUA);

            TextComponent indexPart = new TextComponent("[" + index + "] ");
            indexPart.setColor(actionable ? ChatColor.AQUA : ChatColor.DARK_GRAY);

            TextComponent titlePart = new TextComponent(indicator + entry.title());
            titlePart.setColor(toBungeeColor(titlePalette));
            titlePart.setBold(entry.highlighted());

            TextComponent line = new TextComponent();
            line.addExtra(rail);
            line.addExtra(indexPart);
            line.addExtra(titlePart);

            if (actionable) {
                String cmd = "/" + label + " menu " + index;
                String hover = loreLines.isEmpty() ? cmd : String.join("\n", loreLines) + "\n› " + cmd;
                line.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd));
                line.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hover)));
            }
            player.sendMessage(line);

            for (String loreLine : loreLines) {
                player.sendMessage(TextComponent.fromLegacy(
                        BlbxPalette.BRAND_SECONDARY.legacyCode() + "│    " + ControlPanelStyle.formatLoreLineLegacy(loreLine)
                ));
            }
        }

        player.sendMessage(TextComponent.fromLegacy(
                BlbxPalette.BRAND_SECONDARY.legacyCode() + "╰─ "
                        + BlbxPalette.TEXT_MUTED.legacyCode()
                        + "Use /" + label + " menu <number> | back | confirm | save | cancel | close"
        ));
    }

    private static ChatColor toBungeeColor(BlbxPalette palette) {
        return switch (palette) {
            case BRAND_PRIMARY -> ChatColor.AQUA;
            case BRAND_SECONDARY, STATUS_INFO -> ChatColor.DARK_AQUA;
            case BRAND_DEEP -> ChatColor.DARK_GRAY;
            case STATUS_SUCCESS -> ChatColor.GREEN;
            case STATUS_WARNING -> ChatColor.YELLOW;
            case STATUS_ERROR -> ChatColor.RED;
            case TEXT_MUTED -> ChatColor.GRAY;
            default -> ChatColor.WHITE;
        };
    }

    private List<String> enrichLoreIfNeeded(MenuSection section, MenuEntry entry) {
        if (section == MenuSection.INFORMATION && "info.about".equals(entry.id())) {
            List<String> enriched = new ArrayList<>(entry.lore());
            String proxyName = proxyServer.getName() != null ? proxyServer.getName() : "BungeeCord";
            String proxyVersion = proxyServer.getVersion() != null ? proxyServer.getVersion() : "unknown";
            enriched.add("Platform: " + proxyName);
            enriched.add("Proxy: " + proxyVersion);
            enriched.add("Java: " + System.getProperty("java.version", "unknown"));
            return List.copyOf(enriched);
        }
        return entry.lore();
    }

    private static void sendColored(net.md_5.bungee.api.CommandSender recipient, String text, ChatColor color) {
        TextComponent component = new TextComponent(text);
        component.setColor(color);
        recipient.sendMessage(component);
    }

    private String prefixed(String key) {
        return translationService.translate("prefix") + translationService.translate(key);
    }

    private String prefixed(String key, Map<String, String> args) {
        return translationService.translate("prefix") + translationService.translate(key, args);
    }
}
