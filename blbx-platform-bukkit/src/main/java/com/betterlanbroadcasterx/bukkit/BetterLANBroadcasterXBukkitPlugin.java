package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.platform.BukkitBlbxLogger;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

/**
 * Unified Bukkit-ecosystem {@link JavaPlugin} entrypoint for BetterLANBroadcasterX (BLBX).
 *
 * <p>Supports Bukkit, CraftBukkit, Spigot, Paper, Purpur, and Folia (experimental) from one
 * distributable JAR by delegating lifecycle orchestration and capability isolation to
 * {@link BukkitPluginRuntime}.</p>
 */
public final class BetterLANBroadcasterXBukkitPlugin extends JavaPlugin {

    /** bStats service "BetterLANBroadcasterX for Bukkit". */
    private static final int BSTATS_PLUGIN_ID = 36141;

    private BukkitPluginRuntime runtime;

    @Override
    @SuppressWarnings("deprecation") // getDescription() is required for binary compatibility with Bukkit/Spigot 1.18+
    public void onEnable() {
        BukkitBlbxLogger blbxLogger = new BukkitBlbxLogger(getLogger());
        String version = getDescription().getVersion();
        BukkitPluginRuntime candidate = new BukkitPluginRuntime(
                this,
                getServer(),
                getDataFolder().toPath(),
                version != null && !version.isBlank() ? version : "unknown",
                blbxLogger,
                () -> new Metrics(this, BSTATS_PLUGIN_ID)::shutdown
        );
        try {
            candidate.startup();
            this.runtime = candidate;
        } catch (IOException | RuntimeException exception) {
            blbxLogger.error("Disabling BetterLANBroadcasterX due to startup failure.", exception);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        BukkitPluginRuntime current = this.runtime;
        this.runtime = null;
        if (current != null) {
            current.shutdown();
        }
    }

    public BukkitPluginRuntime runtime() {
        return runtime;
    }
}
