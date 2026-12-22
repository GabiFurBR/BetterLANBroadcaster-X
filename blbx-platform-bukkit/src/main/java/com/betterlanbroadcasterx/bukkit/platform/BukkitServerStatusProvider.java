package com.betterlanbroadcasterx.bukkit.platform;

import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import org.bukkit.Server;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe, lock-free {@link ServerStatusProvider} for Bukkit, Spigot, Paper, Purpur, and Folia.
 *
 * <p>Tracks online player count atomically via join/quit events and caches server port/max capacity
 * so the background UDP broadcast thread never calls Bukkit APIs off the server/region thread.</p>
 */
public final class BukkitServerStatusProvider implements ServerStatusProvider, Listener {

    private final AtomicInteger onlinePlayers;
    private volatile int maxPlayers;
    private volatile int serverPort;
    private final boolean acceptsIpv6;

    public BukkitServerStatusProvider(Server server) {
        Objects.requireNonNull(server, "server must not be null");
        this.onlinePlayers = new AtomicInteger(Math.max(0, server.getOnlinePlayers().size()));
        this.maxPlayers = Math.max(0, server.getMaxPlayers());
        this.serverPort = server.getPort();
        this.acceptsIpv6 = ServerStatusProvider.listensOnEveryAddress(server.getIp());
    }

    public BukkitServerStatusProvider(int initialOnline, int maxPlayers, int serverPort) {
        this.onlinePlayers = new AtomicInteger(Math.max(0, initialOnline));
        this.maxPlayers = Math.max(0, maxPlayers);
        this.serverPort = serverPort;
        this.acceptsIpv6 = true;
    }

    /**
     * Refreshes cached snapshot values from the server (invoke only on a safe server/global thread).
     */
    public void refreshFromServer(Server server) {
        Objects.requireNonNull(server, "server must not be null");
        this.onlinePlayers.set(Math.max(0, server.getOnlinePlayers().size()));
        this.maxPlayers = Math.max(0, server.getMaxPlayers());
        this.serverPort = server.getPort();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        onlinePlayers.incrementAndGet();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        onlinePlayers.updateAndGet(current -> Math.max(0, current - 1));
    }

    @Override
    public PlaceholderContext placeholderContext() {
        return new PlaceholderContext(Math.max(0, onlinePlayers.get()), Math.max(0, maxPlayers));
    }

    @Override
    public int detectedServerPort() {
        return serverPort;
    }

    @Override
    public boolean acceptsIpv6() {
        return acceptsIpv6;
    }
}
