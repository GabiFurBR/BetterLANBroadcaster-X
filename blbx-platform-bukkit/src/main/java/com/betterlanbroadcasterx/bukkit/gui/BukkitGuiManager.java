package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.bukkit.command.BukkitCommandSender;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMessageDispatcher;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates the live 54-slot administrative GUI across Bukkit, Spigot, Paper, Purpur, and Folia.
 *
 * <p>Enforces unconditional inventory security, per-player isolated sessions, permission checks on
 * the player's owning thread (main thread or Folia EntityScheduler), and race-free async chat input
 * handoff delegated from either {@link LegacyBukkitChatListener} (Bukkit/Spigot) or
 * {@code PaperAsyncChatListener} (Paper/Purpur/Folia).</p>
 */
public final class BukkitGuiManager implements ControlPanelOpener, Listener {

    /**
     * Thread-safe permission snapshot created only AFTER verifying {@link BlbxIdentity#ADMIN_PERMISSION}
     * on the player's owning thread, ensuring async continuations never invoke Bukkit player state off-thread.
     */
    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final ControlPanelController controller;
    private final BukkitMenuRenderer renderer;
    private final BukkitGuiSessionManager sessionManager;
    private final BukkitPlatformScheduler scheduler;
    private final BukkitMessageDispatcher messageDispatcher;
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
        this(
                controller,
                renderer,
                sessionManager,
                scheduler,
                BukkitMessageDispatcher.legacy(),
                translationService,
                logger
        );
    }

    public BukkitGuiManager(
            ControlPanelController controller,
            BukkitMenuRenderer renderer,
            BukkitGuiSessionManager sessionManager,
            BukkitPlatformScheduler scheduler,
            BukkitMessageDispatcher messageDispatcher,
            TranslationService translationService,
            BlbxLogger logger
    ) {
        this.controller = Objects.requireNonNull(controller, "controller must not be null");
        this.renderer = Objects.requireNonNull(renderer, "renderer must not be null");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.messageDispatcher = Objects.requireNonNull(messageDispatcher, "messageDispatcher must not be null");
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
                messageDispatcher.send(player, prefixed("command.permission_denied"));
                return;
            }
            BukkitGuiSessionManager.ActiveGuiSession active = sessionManager.openNewSession(
                    player.getUniqueId(),
                    session,
                    initialView
            );
            openInventoryOnPlayerThread(player, active, initialView);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!(topInventory.getHolder() instanceof BlbxBukkitInventoryHolder holder)) {
            return;
        }

        // Unconditionally block every inventory manipulation while the BLBX GUI is open.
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
                        logger.error("Error handling BLBX Control Panel click for " + player.getName() + ".", error);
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

    /**
     * Atomically claims an awaiting MOTD chat input from an asynchronous chat event thread without
     * invoking unsafe Bukkit player methods off-thread, then dispatches permission verification,
     * session validation, and inventory updates onto the player's owning scheduler.
     *
     * @return {@code true} if the chat message was claimed by an active BLBX editing session and the
     *         caller should cancel the chat event
     */
    public boolean handleAsyncChatInput(Player player, String rawInput) {
        Objects.requireNonNull(player, "player must not be null");
        UUID playerUuid = player.getUniqueId();
        Optional<UUID> claimedTokenOpt = sessionManager.claimAwaitingTextInput(playerUuid);
        if (claimedTokenOpt.isEmpty()) {
            return false;
        }

        UUID expectedToken = claimedTokenOpt.get();
        String sanitizedInput = rawInput == null ? "" : rawInput.trim();
        scheduler.runForPlayer(player, () -> processClaimedChatInputOnPlayerThread(player, expectedToken, sanitizedInput));
        return true;
    }

    private void processClaimedChatInputOnPlayerThread(Player player, UUID expectedToken, String rawInput) {
        UUID playerUuid = player.getUniqueId();
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(playerUuid);
            messageDispatcher.send(player, prefixed("command.permission_denied"));
            return;
        }
        Optional<BukkitGuiSessionManager.ActiveGuiSession> sessionOpt =
                sessionManager.getValidSession(playerUuid, expectedToken);
        if (sessionOpt.isEmpty()) {
            messageDispatcher.send(player, prefixed("menu.settings.cancelled"));
            return;
        }

        BukkitGuiSessionManager.ActiveGuiSession active = sessionOpt.get();
        if (!active.playerUuid().equals(playerUuid)) {
            messageDispatcher.send(player, prefixed("command.permission_denied"));
            return;
        }

        if ("cancel".equalsIgnoreCase(rawInput) || "cancelar".equalsIgnoreCase(rawInput)) {
            active.coreSession().clearPendingEdit();
            controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession()).whenComplete((result, error) -> {
                if (error != null) {
                    logger.error("Failed to reopen Control Panel after cancelled chat input.", error);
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
                        logger.error("Error submitting MOTD chat input for " + player.getName() + ".", error);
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
        scheduler.runForPlayer(player, () -> openInventoryOnPlayerThread(player, active, view));
    }

    private void openInventoryOnPlayerThread(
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
        scheduler.runForPlayer(player, () -> messageDispatcher.send(player, text));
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
