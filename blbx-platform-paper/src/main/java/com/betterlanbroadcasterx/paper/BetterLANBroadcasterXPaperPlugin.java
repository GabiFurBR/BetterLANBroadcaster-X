package com.betterlanbroadcasterx.paper;

import com.betterlanbroadcasterx.paper.platform.PaperBlbxLogger;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

/**
 * Bukkit/Paper/Purpur {@link JavaPlugin} entrypoint for BetterLANBroadcasterX (BLBX).
 *
 * <p>Delegates all lifecycle orchestration to {@link PaperPluginRuntime} so startup rollback and
 * idempotent shutdown remain cleanly testable.</p>
 */
public final class BetterLANBroadcasterXPaperPlugin extends JavaPlugin {

    private PaperPluginRuntime runtime;

    @Override
    public void onEnable() {
        PaperBlbxLogger logger = new PaperBlbxLogger(getLogger());
        @SuppressWarnings("deprecation")
        String version = getDescription().getVersion();
        PaperPluginRuntime candidate = new PaperPluginRuntime(
                this,
                getServer(),
                getDataFolder().toPath(),
                version,
                logger
        );
        try {
            candidate.startup();
            this.runtime = candidate;
        } catch (IOException | RuntimeException exception) {
            logger.error("Disabling BetterLANBroadcasterX due to startup failure.", exception);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        PaperPluginRuntime current = this.runtime;
        this.runtime = null;
        if (current != null) {
            current.shutdown();
        }
    }

    public PaperPluginRuntime runtime() {
        return runtime;
    }
}
