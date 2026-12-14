package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Objects;

/**
 * Isolated Paper/Purpur/Folia {@link AsyncChatEvent} listener forwarding raw plain-text MOTD
 * input to {@link BukkitGuiManager#handleAsyncChatInput}. Never loaded on standard Spigot/Bukkit.
 */
public final class PaperAsyncChatListener implements Listener {

    private final BukkitGuiManager guiManager;

    public PaperAsyncChatListener(BukkitGuiManager guiManager) {
        this.guiManager = Objects.requireNonNull(guiManager, "guiManager must not be null");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncChat(AsyncChatEvent event) {
        String rawInput = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        if (guiManager.handleAsyncChatInput(event.getPlayer(), rawInput)) {
            event.setCancelled(true);
        }
    }
}
