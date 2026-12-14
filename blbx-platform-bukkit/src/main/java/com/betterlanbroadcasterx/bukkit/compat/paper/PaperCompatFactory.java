package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMessageDispatcher;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.bukkit.Server;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.util.function.UnaryOperator;

/**
 * Isolated factory boundary exposing only pure Bukkit/JDK signatures in its public method
 * descriptors so standard Bukkit/Spigot servers can verify callers without ever loading Paper,
 * Adventure, or Folia classes.
 */
public final class PaperCompatFactory {

    private PaperCompatFactory() {
    }

    public static BukkitPlatformScheduler createFoliaScheduler(Plugin plugin, Server server, BlbxLogger logger) {
        return new FoliaRegionScheduler(plugin, server, logger);
    }

    public static BukkitMenuRenderer createAdventureMenuRenderer(Server server, ServerRuntimeFlavor flavor) {
        return new PaperAdventureMenuRenderer(server, flavor);
    }

    public static Listener createAsyncChatListener(BukkitGuiManager guiManager) {
        return new PaperAsyncChatListener(guiManager);
    }

    public static BukkitMessageDispatcher createAdventureMessageDispatcher() {
        return new PaperAdventureMessageDispatcher();
    }

    public static UnaryOperator<String> createMiniMessageBridge() {
        return new PaperMiniMessageBridge();
    }
}
