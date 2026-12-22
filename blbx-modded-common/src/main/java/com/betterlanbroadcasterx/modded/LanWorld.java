package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;

import java.util.function.Supplier;

/**
 * The world that this player opened to LAN.
 *
 * @param player  name of the player who opened it
 * @param name    world name
 * @param port    port other players connect to
 * @param players current and maximum players, read from the announcement thread
 */
record LanWorld(String player, String name, int port, Supplier<PlaceholderContext> players)
        implements ServerStatusProvider {

    @Override
    public PlaceholderContext placeholderContext() {
        return players.get();
    }

    @Override
    public int detectedServerPort() {
        return port;
    }
}
