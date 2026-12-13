package com.betterlanbroadcasterx.core.placeholder;

/**
 * Immutable thread-safe snapshot of core server metrics available for MOTD placeholder resolution.
 *
 * @param onlinePlayers current online player count ({@code >= 0})
 * @param maxPlayers    configured maximum player capacity ({@code >= 0})
 */
public record PlaceholderContext(int onlinePlayers, int maxPlayers) {

    public PlaceholderContext {
        if (onlinePlayers < 0) {
            throw new IllegalArgumentException("onlinePlayers must not be negative, got: " + onlinePlayers);
        }
        if (maxPlayers < 0) {
            throw new IllegalArgumentException("maxPlayers must not be negative, got: " + maxPlayers);
        }
    }
}
