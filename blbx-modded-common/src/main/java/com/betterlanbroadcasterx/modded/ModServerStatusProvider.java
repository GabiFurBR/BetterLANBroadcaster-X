package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import net.minecraft.server.MinecraftServer;

import java.util.Objects;

/**
 * Reads the player counts and the listening port of a dedicated server.
 *
 * <p>Called from the broadcast thread. These getters only read counters, never world state.</p>
 */
final class ModServerStatusProvider implements ServerStatusProvider {

    private final MinecraftServer server;

    ModServerStatusProvider(MinecraftServer server) {
        this.server = Objects.requireNonNull(server, "server must not be null");
    }

    @Override
    public PlaceholderContext placeholderContext() {
        return new PlaceholderContext(
                Math.max(0, server.getPlayerCount()),
                Math.max(0, server.getPlayerList().getMaxPlayers())
        );
    }

    @Override
    public int detectedServerPort() {
        return server.getPort();
    }

    @Override
    public boolean acceptsIpv6() {
        return ServerStatusProvider.listensOnEveryAddress(server.getLocalIp());
    }
}
