package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.platform.BukkitBlbxLogger;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

/**
 * Bukkit/Spigot entrypoint for BetterLANBroadcasterX (BLBX).
 */
public final class BetterLANBroadcasterXBukkitPlugin extends JavaPlugin {

    private BukkitPluginRuntime runtime;

    @Override
    public void onEnable() {
        BukkitBlbxLogger blbxLogger = new BukkitBlbxLogger(getLogger());
        String version = getDescription().getVersion();
        this.runtime = new BukkitPluginRuntime(
                this,
                getServer(),
                getDataFolder().toPath(),
                version != null ? version : "unknown",
                blbxLogger
        );
        try {
            runtime.startup();
        } catch (IOException | RuntimeException exception) {
            blbxLogger.error("Disabling BetterLANBroadcasterX (Bukkit/Spigot) due to startup failure.", exception);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (runtime != null) {
            runtime.shutdown();
        }
    }
}
