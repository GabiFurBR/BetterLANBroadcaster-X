package com.betterlanbroadcasterx.bukkit.compat.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.function.UnaryOperator;

/**
 * Isolated Adventure MiniMessage-to-legacy-section converter for LAN broadcast MOTDs on
 * Paper, Purpur, and Folia. Never loaded on standard Bukkit or Spigot servers.
 */
public final class PaperMiniMessageBridge implements UnaryOperator<String> {

    @Override
    public String apply(String input) {
        Component component = MiniMessage.miniMessage().deserialize(input);
        return LegacyComponentSerializer.legacySection().serialize(component);
    }
}
