package com.betterlanbroadcasterx.bukkit.scheduler;

import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import org.bukkit.entity.Player;

/**
 * Unified Bukkit-ecosystem scheduler extending {@link BlbxScheduler} with safe global and
 * player-bound execution primitives.
 *
 * <p>Implementations cleanly separate standard main-thread scheduling ({@link BukkitMainThreadScheduler})
 * from Folia's regionized scheduling ({@code FoliaRegionScheduler}).</p>
 */
public interface BukkitPlatformScheduler extends BlbxScheduler {

    /**
     * Executes a task on the server main thread (Bukkit/Spigot/Paper/Purpur) or GlobalRegionScheduler (Folia).
     */
    void runGlobal(Runnable task);

    /**
     * Executes a task bound to a specific player (main thread on Bukkit/Spigot/Paper/Purpur,
     * EntityScheduler on Folia). Tasks are skipped cleanly if the player is offline or retired.
     */
    void runForPlayer(Player player, Runnable task);

    /**
     * Returns {@code true} when backed by Folia's regionized schedulers.
     */
    boolean isFolia();
}
