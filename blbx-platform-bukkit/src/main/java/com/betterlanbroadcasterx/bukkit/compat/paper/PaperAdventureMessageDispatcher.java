package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.platform.BukkitMessageDispatcher;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

import java.util.Objects;

/**
 * Isolated Paper/Purpur/Folia {@link BukkitMessageDispatcher} that deserializes legacy-section
 * formatted text into Adventure {@link Component} instances with clickable links.
 */
public final class PaperAdventureMessageDispatcher implements BukkitMessageDispatcher {

    private static final LegacyComponentSerializer SERIALIZER =
            LegacyComponentSerializer.builder().extractUrls().build();

    @Override
    public void send(CommandSender recipient, String legacyMessage) {
        Objects.requireNonNull(recipient, "recipient must not be null");
        if (legacyMessage == null || legacyMessage.isEmpty()) {
            return;
        }
        Component component = SERIALIZER.deserialize(legacyMessage);
        recipient.sendMessage(component);
    }
}
