package com.betterlanbroadcasterx.bungee.platform;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import net.md_5.bungee.api.ProxyConfig;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.config.ListenerInfo;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Collection;
import java.util.Objects;

/**
 * Thread-safe {@link ServerStatusProvider} backed by real BungeeCord / Waterfall proxy listeners.
 *
 * <p>Resolves {@code {online}} from {@link ProxyServer#getOnlineCount()}, {@code {max}} from
 * configured {@link ListenerInfo} entries, and the advertised port deterministically from the first
 * active TCP listener's {@link InetSocketAddress} — never guessing 25565 or reading a backend port.</p>
 */
public final class BungeeServerStatusProvider implements ServerStatusProvider {

    private final ProxyServer proxyServer;

    public BungeeServerStatusProvider(ProxyServer proxyServer) {
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer must not be null");
    }

    @Override
    public PlaceholderContext placeholderContext() {
        int online = Math.max(0, proxyServer.getOnlineCount());
        int max = resolveMaxPlayers();
        return new PlaceholderContext(online, max);
    }

    @Override
    public int detectedServerPort() {
        InetSocketAddress address = listenerAddress();
        return address == null ? 0 : address.getPort();
    }

    @Override
    public boolean acceptsIpv6() {
        return ServerStatusProvider.listensOnEveryAddress(listenerAddress());
    }

    @SuppressWarnings("deprecation") // ProxyConfig is the only public BungeeCord 1.20 API exposing ListenerInfo
    private InetSocketAddress listenerAddress() {
        ProxyConfig config = proxyServer.getConfig();
        if (config == null) {
            return null;
        }
        Collection<ListenerInfo> listeners = config.getListeners();
        if (listeners == null || listeners.isEmpty()) {
            return null;
        }
        for (ListenerInfo listener : listeners) {
            if (listener == null) {
                continue;
            }
            SocketAddress address = listener.getSocketAddress();
            if (address instanceof InetSocketAddress inet) {
                int port = inet.getPort();
                if (port >= 1 && port <= 65_535) {
                    return inet;
                }
            }
        }
        return null;
    }

    @SuppressWarnings("deprecation") // ProxyConfig is the only public BungeeCord 1.20 API exposing ListenerInfo/playerLimit
    private int resolveMaxPlayers() {
        ProxyConfig config = proxyServer.getConfig();
        if (config == null) {
            return 0;
        }
        Collection<ListenerInfo> listeners = config.getListeners();
        if (listeners != null) {
            for (ListenerInfo listener : listeners) {
                if (listener != null && listener.getMaxPlayers() > 0) {
                    return listener.getMaxPlayers();
                }
            }
        }
        int playerLimit = config.getPlayerLimit();
        return Math.max(0, playerLimit);
    }
}
