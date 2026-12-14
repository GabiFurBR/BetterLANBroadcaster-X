package com.betterlanbroadcasterx.bukkit.scheduler;

import com.betterlanbroadcasterx.bukkit.compat.paper.PaperCompatFactory;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

/**
 * Selects the isolated {@link BukkitPlatformScheduler} implementation matching the detected runtime.
 *
 * <p>On Folia, delegates strictly to {@link PaperCompatFactory#createFoliaScheduler} and never falls
 * back to {@link BukkitMainThreadScheduler}. On Bukkit/Spigot/Paper/Purpur, Folia classes are never loaded.</p>
 */
public final class PlatformSchedulerFactory {

    private PlatformSchedulerFactory() {
    }

    public static BukkitPlatformScheduler create(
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
            logger.warn("Folia environment detected. Activating isolated Folia regionized scheduler "
                    + "(Experimental — initial homologation on Folia 1.21.11; not production-certified).");
            return PaperCompatFactory.createFoliaScheduler(plugin, server, logger);
        }
        return new BukkitMainThreadScheduler(plugin, server, logger);
    }
}
