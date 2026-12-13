package com.betterlanbroadcasterx.paper.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import org.bukkit.entity.Player;

/**
 * Platform scheduler contract isolating Paper's main-thread scheduler from the experimental
 * Folia regionalized scheduler (GlobalRegionScheduler / EntityScheduler / AsyncScheduler).
 */
public interface PaperPlatformScheduler extends BlbxScheduler {

    /**
     * @return {@code true} when backed by the experimental Folia scheduler adapter
     */
    boolean isFoliaExperimental();

    /**
     * Runs a server-global task on the appropriate thread (main thread on Paper,
     * GlobalRegionScheduler on Folia).
     */
    void runGlobal(Runnable task);

    /**
     * Runs a player-scoped operation (such as opening/closing an inventory) on the appropriate
     * thread for that player (main thread on Paper, EntityScheduler on Folia).
     */
    void runForPlayer(Player player, Runnable task);
}
