package com.betterlanbroadcasterx.core.command;

import com.betterlanbroadcasterx.core.platform.PermissionSubject;

/**
 * Platform-independent abstraction for a command sender (console or player).
 *
 * <p>Future Velocity adapters return {@code false} for {@link #supportsGraphicalMenu()} even for
 * players, since Velocity does not expose chest-style inventory GUIs.</p>
 */
public interface CommandSender extends PermissionSubject {

    String name();

    boolean isPlayer();

    void sendMessage(String message);

    default boolean supportsGraphicalMenu() {
        return isPlayer();
    }
}
