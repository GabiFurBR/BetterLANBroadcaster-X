package com.betterlanbroadcasterx.velocity.platform;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.config.ProxyConfig;

import java.net.InetSocketAddress;
import java.util.Objects;

/**
 * Thread-safe {@link ServerStatusProvider} backed by real Velocity proxy state.
 *
 * <p>Resolves {@code {online}} from {@link ProxyServer#getPlayerCount()}, {@code {max}} from
 * {@link ProxyConfig#getShowMaxPlayers()}, and the advertised LAN port from Velocity's actual
 * listening socket ({@link ProxyServer#getBoundAddress()}) — never guessing 25565 or reading a
 * random backend server's port.</p>
 */
public final class VelocityServerStatusProvider implements ServerStatusProvider {

    private final ProxyServer proxyServer;

    public VelocityServerStatusProvider(ProxyServer proxyServer) {
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer must not be null");
    }

    @Override
    public PlaceholderContext placeholderContext() {
        int online = Math.max(0, proxyServer.getPlayerCount());
        ProxyConfig config = proxyServer.getConfiguration();
        int max = config != null ? Math.max(0, config.getShowMaxPlayers()) : 0;
        return new PlaceholderContext(online, max);
    }

    @Override
    public int detectedServerPort() {
        InetSocketAddress bound = proxyServer.getBoundAddress();
        if (bound == null) {
            return 0;
        }
        int port = bound.getPort();
        return (port >= 1 && port <= 65_535) ? port : 0;
    }

    @Override
    public boolean acceptsIpv6() {
        return ServerStatusProvider.listensOnEveryAddress(proxyServer.getBoundAddress());
    }
}
