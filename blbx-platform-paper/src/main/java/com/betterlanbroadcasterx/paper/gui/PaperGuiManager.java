package com.betterlanbroadcasterx.paper.gui;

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
import com.betterlanbroadcasterx.paper.command.PaperCommandSender;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
 * Coordinates the live 54-slot Paper GUI, enforcing inventory security, per-player sessions,
 * permission checks on the entity/main thread, safe async chat input handoff, and Paper/Folia thread safety.
 */
public final class PaperGuiManager implements ControlPanelOpener, Listener {

    /**
     * Thread-safe permission snapshot created only AFTER verifying {@link BlbxIdentity#ADMIN_PERMISSION}
     * on the player's owning thread (Paper main thread or Folia EntityScheduler), ensuring async
     * controller continuations never touch Bukkit player state off-thread.
     */
    private static final PermissionSubject VERIFIED_ADMIN_SUBJECT =
            permission -> BlbxIdentity.ADMIN_PERMISSION.equals(permission);

    private final ControlPanelController controller;
    private final PaperMenuRenderer renderer;
    private final PaperGuiSessionManager sessionManager;
    private final PaperPlatformScheduler scheduler;
    private final TranslationService translationService;
    private final BlbxLogger logger;

    public PaperGuiManager(
            ControlPanelController controller,
            PaperMenuRenderer renderer,
            PaperGuiSessionManager sessionManager,
            PaperPlatformScheduler scheduler,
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
        if (!(sender instanceof PaperCommandSender paperSender)
                || !(paperSender.bukkitSender() instanceof Player player)) {
            return;
        }
        scheduler.runForPlayer(player, () -> {
            if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
                player.sendMessage(Component.text(prefixed("command.permission_denied")));
                return;
            }
            PaperGuiSessionManager.ActiveGuiSession active = sessionManager.openNewSession(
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
        if (!(topInventory.getHolder() instanceof BlbxInventoryHolder holder)) {
            return;
        }

        // Unconditionally block every inventory manipulation (move, shift-click, double-click,
        // hotbar number keys, offhand swap, drop, insert/extract) while BLBX GUI is open.
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        // Reject interactions from any player who does not own this GUI session.
        if (!holder.ownerUuid().equals(player.getUniqueId())) {
            sendPlayerMessage(player, prefixed("command.permission_denied"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        // Re-verify administrative permission on every click (runs on entity/main thread).
        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(player.getUniqueId());
            sendPlayerMessage(player, prefixed("command.permission_denied"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        // Ignore bottom-inventory clicks and non-activation click types (shift, hotbar, swap, drop, double-click).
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

        Optional<PaperGuiSessionManager.ActiveGuiSession> sessionOpt =
                sessionManager.getValidSession(player.getUniqueId(), holder.sessionToken());
        if (sessionOpt.isEmpty()) {
            sendPlayerMessage(player, prefixed("menu.settings.cancelled"));
            scheduler.runForPlayer(player, player::closeInventory);
            return;
        }

        PaperGuiSessionManager.ActiveGuiSession active = sessionOpt.get();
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
        if (event.getView().getTopInventory().getHolder() instanceof BlbxInventoryHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof BlbxInventoryHolder holder)) {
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
     * Captures chat input for an active MOTD editing session without invoking unsafe Bukkit player
     * methods on the asynchronous chat thread.
     *
     * <p>Only reads immutable player UUID and immutable Adventure message text off-thread, atomically
     * claims the pending input slot to prevent duplicate submissions, cancels the chat broadcast,
     * and dispatches permission checks, session validation, controller invocation, and inventory
     * reopening onto the player's scheduler (Paper main thread or Folia EntityScheduler).</p>
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();
        Optional<UUID> claimedTokenOpt = sessionManager.claimAwaitingTextInput(playerUuid);
        if (claimedTokenOpt.isEmpty()) {
            return;
        }

        event.setCancelled(true);
        UUID expectedSessionToken = claimedTokenOpt.get();
        String rawInput = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();

        scheduler.runForPlayer(player, () -> processClaimedChatInputOnPlayerThread(player, expectedSessionToken, rawInput));
    }

    private void processClaimedChatInputOnPlayerThread(Player player, UUID expectedSessionToken, String rawInput) {
        UUID playerUuid = player.getUniqueId();

        if (!player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            sessionManager.remove(playerUuid);
            player.sendMessage(Component.text(prefixed("command.permission_denied")));
            return;
        }

        Optional<PaperGuiSessionManager.ActiveGuiSession> sessionOpt =
                sessionManager.getValidSession(playerUuid, expectedSessionToken);
        if (sessionOpt.isEmpty()) {
            player.sendMessage(Component.text(prefixed("menu.settings.cancelled")));
            return;
        }

        PaperGuiSessionManager.ActiveGuiSession active = sessionOpt.get();
        if (!active.playerUuid().equals(playerUuid)) {
            player.sendMessage(Component.text(prefixed("command.permission_denied")));
            return;
        }

        if ("cancel".equalsIgnoreCase(rawInput) || "cancelar".equalsIgnoreCase(rawInput)) {
            active.coreSession().clearPendingEdit();
            controller.render(VERIFIED_ADMIN_SUBJECT, active.coreSession()).whenComplete((result, error) -> {
                if (error != null) {
                    logger.error("Failed to reopen Control Panel after cancelled text input.", error);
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
            PaperGuiSessionManager.ActiveGuiSession active,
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
            PaperGuiSessionManager.ActiveGuiSession active,
            MenuView view
    ) {
        scheduler.runForPlayer(player, () -> openInventoryOnPlayerThread(player, active, view));
    }

    private void openInventoryOnPlayerThread(
            Player player,
            PaperGuiSessionManager.ActiveGuiSession active,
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
        Component component = LegacyComponentSerializer.legacySection().deserialize(text);
        scheduler.runForPlayer(player, () -> player.sendMessage(component));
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
