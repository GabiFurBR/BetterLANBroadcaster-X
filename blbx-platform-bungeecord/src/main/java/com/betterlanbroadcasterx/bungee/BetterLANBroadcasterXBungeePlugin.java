package com.betterlanbroadcasterx.bungee;

import com.betterlanbroadcasterx.bungee.platform.BungeeBlbxLogger;
import net.md_5.bungee.api.plugin.Plugin;
import org.bstats.bungeecord.Metrics;

import java.io.IOException;

/**
 * BungeeCord and Waterfall (legacy) entrypoint for BetterLANBroadcasterX (BLBX).
 */
public final class BetterLANBroadcasterXBungeePlugin extends Plugin {

    /** bStats service "BetterLANBroadcasterX for BungeeCord". */
    private static final int BSTATS_PLUGIN_ID = 36142;

    private BungeePluginRuntime runtime;

    @Override
    public void onEnable() {
        BungeeBlbxLogger blbxLogger = new BungeeBlbxLogger(getLogger());
        String version = getDescription() != null && getDescription().getVersion() != null
                ? getDescription().getVersion()
                : "unknown";
        this.runtime = new BungeePluginRuntime(
                this,
                getProxy(),
                getDataFolder().toPath(),
                version,
                blbxLogger,
                () -> new Metrics(this, BSTATS_PLUGIN_ID)::shutdown
        );
        try {
            runtime.startup();
        } catch (IOException | RuntimeException exception) {
            blbxLogger.error("BetterLANBroadcasterX (BungeeCord) failed to enable and remains inactive.", exception);
        }
    }

    @Override
    public void onDisable() {
        if (runtime != null) {
            runtime.shutdown();
        }
    }
}
