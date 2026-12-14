package com.betterlanbroadcasterx.bukkit.platform;

import org.bukkit.command.CommandSender;

import java.util.Objects;

/**
 * Abstraction for sending formatted legacy-section ({@code §}) messages to Bukkit senders.
 *
 * <p>On standard Bukkit/Spigot, delegates directly to {@link CommandSender#sendMessage(String)}.
 * On Paper/Purpur/Folia, an isolated Adventure implementation deserializes into rich components.</p>
 */
@FunctionalInterface
public interface BukkitMessageDispatcher {

    void send(CommandSender recipient, String legacyMessage);

    static BukkitMessageDispatcher legacy() {
        return (recipient, legacyMessage) -> {
            Objects.requireNonNull(recipient, "recipient must not be null");
            if (legacyMessage != null && !legacyMessage.isEmpty()) {
                recipient.sendMessage(legacyMessage);
            }
        };
    }
}
