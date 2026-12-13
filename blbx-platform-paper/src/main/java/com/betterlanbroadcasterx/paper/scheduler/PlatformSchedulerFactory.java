package com.betterlanbroadcasterx.paper.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.paper.platform.ServerRuntimeFlavor;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

/**
 * Selects the isolated {@link PaperPlatformScheduler} implementation matching the detected runtime.
 *
 * <p>When Folia is detected, never falls back to {@link PaperServerScheduler}.</p>
 */
public final class PlatformSchedulerFactory {

    private PlatformSchedulerFactory() {
    }

    public static PaperPlatformScheduler create(
            ServerRuntimeFlavor flavor,
            Plugin plugin,
            Server server,
            BlbxLogger logger
    ) {
        Objects.requireNonNull(flavor, "flavor must not be null");
        Objects.requireNonNull(plugin, "plugin must not be null");
        Objects.requireNonNull(server, "server must not be null");
        Objects.requireNonNull(logger, "logger must not be null");

        if (flavor.isFolia()) {
            logger.warn("Folia environment detected. Activating experimental Folia scheduler "
                    + "(Experimental — not officially supported or production-certified).");
            return new FoliaExperimentalScheduler(plugin, server, logger);
        }
        return new PaperServerScheduler(plugin, server, logger);
    }
}
