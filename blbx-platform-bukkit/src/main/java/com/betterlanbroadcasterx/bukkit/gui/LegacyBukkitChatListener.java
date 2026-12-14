package com.betterlanbroadcasterx.bukkit.gui;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Objects;

/**
 * Pure Bukkit/Spigot chat input listener for MOTD editing, registered when Paper's
 * {@code AsyncChatEvent} is not present at runtime.
 */
@SuppressWarnings("deprecation") // Standard Bukkit chat event required on Spigot/CraftBukkit
public final class LegacyBukkitChatListener implements Listener {

    private final BukkitGuiManager guiManager;

    public LegacyBukkitChatListener(BukkitGuiManager guiManager) {
        this.guiManager = Objects.requireNonNull(guiManager, "guiManager must not be null");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        String rawMessage = event.getMessage() == null ? "" : event.getMessage().trim();
        if (guiManager.handleAsyncChatInput(event.getPlayer(), rawMessage)) {
            event.setCancelled(true);
        }
    }
}
