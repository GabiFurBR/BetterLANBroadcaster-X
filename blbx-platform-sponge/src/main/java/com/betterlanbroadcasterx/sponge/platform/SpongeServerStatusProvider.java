package com.betterlanbroadcasterx.sponge.platform;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import org.spongepowered.api.Server;

import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe {@link ServerStatusProvider} for Sponge servers.
 *
 * <p>Caches the server's bound port and refreshes player counts safely on the server thread when
 * notified, while exposing lock-free reads for the UDP multicast background worker.</p>
 */
public final class SpongeServerStatusProvider implements ServerStatusProvider {

    private final AtomicInteger onlinePlayers = new AtomicInteger(0);
    private volatile int maxPlayers;
    private volatile int boundPort;
    private volatile boolean acceptsIpv6 = true;

    public SpongeServerStatusProvider(Server server) {
        Objects.requireNonNull(server, "server must not be null");
        refreshFromServer(server);
    }

    public SpongeServerStatusProvider(int initialOnline, int maxPlayers, int boundPort) {
        this.onlinePlayers.set(Math.max(0, initialOnline));
        this.maxPlayers = Math.max(0, maxPlayers);
        this.boundPort = (boundPort >= 1 && boundPort <= 65_535) ? boundPort : 0;
    }

    public void refreshFromServer(Server server) {
        Objects.requireNonNull(server, "server must not be null");
        this.onlinePlayers.set(Math.max(0, server.onlinePlayers().size()));
        this.maxPlayers = Math.max(0, server.maxPlayers());
        Optional<InetSocketAddress> bound = server.boundAddress();
        int port = bound.map(InetSocketAddress::getPort).orElse(0);
        this.boundPort = (port >= 1 && port <= 65_535) ? port : 0;
        // Sponge reports an empty server-ip as localhost.
        this.acceptsIpv6 = bound.map(InetSocketAddress::getAddress)
                .map(address -> address.isAnyLocalAddress() || address.isLoopbackAddress())
                .orElse(true);
    }

    public void onPlayerJoin() {
        onlinePlayers.incrementAndGet();
    }

    public void onPlayerDisconnect() {
        onlinePlayers.updateAndGet(current -> Math.max(0, current - 1));
    }

    @Override
    public PlaceholderContext placeholderContext() {
        return new PlaceholderContext(Math.max(0, onlinePlayers.get()), Math.max(0, maxPlayers));
    }

    @Override
    public int detectedServerPort() {
        return boundPort;
    }

    @Override
    public boolean acceptsIpv6() {
        return acceptsIpv6;
    }
}
