package com.betterlanbroadcasterx.paper.platform;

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
 * Thread-safe, lock-free {@link ServerStatusProvider} for Paper, Purpur, and experimental Folia.
 *
 * <p>Tracks player count atomically via join/quit events and caches server port/max capacity so the
 * UDP multicast background thread never invokes Bukkit server APIs off-thread.</p>
 */
public final class PaperServerStatusProvider implements ServerStatusProvider, Listener {

    private final AtomicInteger onlinePlayers;
    private volatile int maxPlayers;
    private volatile int serverPort;

    public PaperServerStatusProvider(Server server) {
        Objects.requireNonNull(server, "server must not be null");
        this.onlinePlayers = new AtomicInteger(Math.max(0, server.getOnlinePlayers().size()));
        this.maxPlayers = Math.max(0, server.getMaxPlayers());
        this.serverPort = server.getPort();
    }

    public PaperServerStatusProvider(int initialOnline, int maxPlayers, int serverPort) {
        this.onlinePlayers = new AtomicInteger(Math.max(0, initialOnline));
        this.maxPlayers = Math.max(0, maxPlayers);
        this.serverPort = serverPort;
    }

    /**
     * Refreshes cached snapshot values from the server (must only be invoked from a safe global/main thread).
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
}
