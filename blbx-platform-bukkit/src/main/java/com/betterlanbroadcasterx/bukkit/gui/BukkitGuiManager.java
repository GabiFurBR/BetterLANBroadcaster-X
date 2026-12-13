package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.bukkit.command.BukkitCommandSender;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.CommandSender;
import com.betterlanbroadcasterx.core.command.ControlPanelOpener;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuInteractionResult;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates the 54-slot Bukkit/Spigot administrative GUI with full inventory protection,
 * independent per-player sessions, and main-thread-dispatched {@link AsyncPlayerChatEvent} MOTD editing.
 */
public final class BukkitGuiManager implements ControlPanelOpener, Listener {

    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final ControlPanelController controller;
    private final BukkitMenuRenderer renderer;
    private final BukkitGuiSessionManager sessionManager;
    private final BukkitPlatformScheduler scheduler;
    private final TranslationService translationService;
    private final BlbxLogger logger;

    public BukkitGuiManager(
            ControlPanelController controller,
            BukkitMenuRenderer renderer,
            BukkitGuiSessionManager sessionManager,
            BukkitPlatformScheduler scheduler,
            TranslationService translationService,
            BlbxLogger logger
    ) {
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        this.renderer = Objects.requireNonNull(renderer, "renderer must not be null");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void open(CommandSender sender, ControlPanelSession session, MenuView initialView) {
        if (!(sender instanceof BukkitCommandSender bukkitSender)
                || !(bukkitSender.bukkitSender() instanceof Player player)) {
            return;
        }
        scheduler.runForPlayer(player, () -> {
            if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
                player.sendMessage(prefixed("command.permission_denied"));
                return;
            }
            BukkitGuiSessionManager.ActiveGuiSession active = sessionManager.openNewSession(
                    player.getUniqueId(),
                    session,
                    initialView
            );
            openInventoryOnMainThread(player, active, initialView);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!(topInventory.getHolder() instanceof BlbxBukkitInventoryHolder holder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!holder.ownerUuid().equals(player.getUniqueId())) {
            sendPlayerMessage(player, prefixed("command.permission_denied"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(player.getUniqueId());
            sendPlayerMessage(player, prefixed("command.permission_denied"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (event.getClickedInventory() == null || event.getClickedInventory() != topInventory) {
            return;
        }
        ClickType clickType = event.getClick();
        if (clickType != ClickType.LEFT && clickType != ClickType.RIGHT) {
            return;
        }
        int slot = event.getSlot();
        if (slot < 0 || slot >= topInventory.getSize()) {
            return;
        }

        Optional<BukkitGuiSessionManager.ActiveGuiSession> sessionOpt =
                sessionManager.getValidSession(player.getUniqueId(), holder.sessionToken());
        if (sessionOpt.isEmpty()) {
            sendPlayerMessage(player, prefixed("menu.settings.cancelled"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        BukkitGuiSessionManager.ActiveGuiSession active = sessionOpt.get();
        controller.handleClick(VERIFIED_ADMIN_SUBJECT, active.coreSession(), active.currentView(), slot)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        logger.error("Error handling BLBX Bukkit Control Panel click for " + player.getName() + ".", error);
                        return;
                    }
                    applyInteractionResult(player, active, result);
                });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof BlbxBukkitInventoryHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof BlbxBukkitInventoryHolder holder)) {
            return;
        }
        UUID playerUuid = event.getPlayer().getUniqueId();
        sessionManager.getSession(playerUuid).ifPresent(active -> {
            if (active.sessionToken().equals(holder.sessionToken())
                    && !active.isTransitioning()
                    && !active.isAwaitingTextInput()) {
                sessionManager.remove(playerUuid);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        sessionManager.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();
        Optional<UUID> claimedTokenOpt = sessionManager.claimAwaitingTextInput(playerUuid);
        if (claimedTokenOpt.isEmpty()) {
            return;
        }

        event.setCancelled(true);
        UUID expectedToken = claimedTokenOpt.get();
        String rawInput = event.getMessage() == null ? "" : event.getMessage().trim();

        scheduler.runForPlayer(player, () -> processClaimedChatInputOnMainThread(player, expectedToken, rawInput));
    }

    private void processClaimedChatInputOnMainThread(Player player, UUID expectedToken, String rawInput) {
        UUID playerUuid = player.getUniqueId();
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(playerUuid);
            player.sendMessage(prefixed("command.permission_denied"));
            return;
        }
        Optional<BukkitGuiSessionManager.ActiveGuiSession> sessionOpt =
                sessionManager.getValidSession(playerUuid, expectedToken);
        if (sessionOpt.isEmpty()) {
            player.sendMessage(prefixed("menu.settings.cancelled"));
            return;
        }

        BukkitGuiSessionManager.ActiveGuiSession active = sessionOpt.get();
        if ("cancel".equalsIgnoreCase(rawInput) || "cancelar".equalsIgnoreCase(rawInput)) {
            active.coreSession().clearPendingEdit();
            controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession()).whenComplete((result, error) -> {
                if (error != null) {
                    logger.error("Failed to reopen Bukkit Control Panel after cancelled chat input.", error);
                    return;
                }
                sendPlayerMessage(player, prefixed("menu.settings.cancelled"));
                if (result != null && result.updatedView() != null) {
                    openInventoryForPlayer(player, active, result.updatedView());
                }
            });
            return;
        }

        controller.submitTextInput(VERIFIED_ADMIN_SUBJECT, active.coreSession(), rawInput)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        logger.error("Error submitting MOTD chat input on Bukkit for " + player.getName() + ".", error);
                        return;
                    }
                    applyInteractionResult(player, active, result);
                });
    }

    public void closeAllSessions() {
        sessionManager.clearAll();
    }

    private void applyInteractionResult(
            Player player,
            BukkitGuiSessionManager.ActiveGuiSession active,
            MenuInteractionResult result
    ) {
        if (result == null) {
            return;
        }
        if (!result.allowed()) {
            sessionManager.remove(player.getUniqueId());
            if (result.feedbackMessage() != null) {
                sendPlayerMessage(player, formatFeedback(BlbxPalette.STATUS_ERROR, "✖", result.feedbackMessage()));
            }
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (result.shouldClose()) {
            sessionManager.remove(player.getUniqueId());
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (result.requestsTextInput()) {
            sessionManager.markAwaitingTextInput(active);
            sendPlayerMessage(
                    player,
                    formatFeedback(BlbxPalette.BRAND_PRIMARY, "✎", result.textInputPrompt())
                            + BlbxPalette.TEXT_MUTED.legacyCode() + " (type 'cancel' to abort)"
            );
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }
        if (result.feedbackMessage() != null && !result.feedbackMessage().isBlank()) {
            sendPlayerMessage(player, formatFeedback(BlbxPalette.STATUS_SUCCESS, "●", result.feedbackMessage()));
        }
        if (result.updatedView() != null) {
            openInventoryForPlayer(player, active, result.updatedView());
        }
    }

    private void openInventoryForPlayer(
            Player player,
            BukkitGuiSessionManager.ActiveGuiSession active,
            MenuView view
    ) {
        scheduler.runForPlayer(player, () -> openInventoryOnMainThread(player, active, view));
    }

    private void openInventoryOnMainThread(
            Player player,
            BukkitGuiSessionManager.ActiveGuiSession active,
            MenuView view
    ) {
        if (sessionManager.getValidSession(player.getUniqueId(), active.sessionToken()).isEmpty()) {
            return;
        }
        active.updateView(view);
        active.setTransitioning(true);
        try {
            Inventory inventory = renderer.render(player.getUniqueId(), active.sessionToken(), view);
            player.openInventory(inventory);
        } finally {
            active.setTransitioning(false);
        }
    }

    private void sendPlayerMessage(Player player, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        scheduler.runForPlayer(player, () -> player.sendMessage(text));
    }

    private String prefixed(String key) {
        BlbxPalette color = "command.permission_denied".equals(key)
                ? BlbxPalette.STATUS_ERROR
                : BlbxPalette.STATUS_WARNING;
        String glyph = color == BlbxPalette.STATUS_ERROR ? "✖" : "▲";
        return formatFeedback(color, glyph, translationService.translate(key));
    }

    private static String formatFeedback(BlbxPalette color, String glyph, String text) {
        return BlbxPalette.brandBadge() + color.legacyCode() + glyph + " "
                + BlbxPalette.TEXT_PRIMARY.legacyCode() + text;
    }
}
