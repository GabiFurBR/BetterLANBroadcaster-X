package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.platform.BukkitMessageDispatcher;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

import java.util.Objects;

/**
 * Isolated Paper/Purpur/Folia {@link BukkitMessageDispatcher} that deserializes legacy-section
 * formatted text into Adventure {@link Component} instances.
 */
public final class PaperAdventureMessageDispatcher implements BukkitMessageDispatcher {

    @Override
    public void send(CommandSender recipient, String legacyMessage) {
        Objects.requireNonNull(recipient, "recipient must not be null");
        if (legacyMessage == null || legacyMessage.isEmpty()) {
            return;
        }
        Component component = LegacyComponentSerializer.legacySection().deserialize(legacyMessage);
        recipient.sendMessage(component);
    }
}
