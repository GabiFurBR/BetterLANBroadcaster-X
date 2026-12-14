package com.betterlanbroadcasterx.bukkit.platform;

import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Runtime feature probe that decides whether optional Paper/Adventure/Folia compatibility adapters
 * may be loaded safely without causing linkage failures on standard Bukkit or Spigot servers.
 */
public record BukkitRuntimeCapabilities(
        boolean paperAdventureInventory,
        boolean paperAsyncChat,
        boolean adventureMiniMessage,
        boolean paperAdventureMessaging
) {

    private static final String ADVENTURE_COMPONENT = "net.kyori.adventure.text.Component";
    private static final String ADVENTURE_LEGACY_SERIALIZER = "net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer";
    private static final String ADVENTURE_PLAIN_SERIALIZER = "net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer";
    private static final String ADVENTURE_MINIMESSAGE = "net.kyori.adventure.text.minimessage.MiniMessage";
    private static final String PAPER_ASYNC_CHAT_EVENT = "io.papermc.paper.event.player.AsyncChatEvent";

    public static BukkitRuntimeCapabilities legacyBukkitOnly() {
        return new BukkitRuntimeCapabilities(false, false, false, false);
    }

    public static BukkitRuntimeCapabilities fullPaper() {
        return new BukkitRuntimeCapabilities(true, true, true, true);
    }

    public static BukkitRuntimeCapabilities detect() {
        Class<?> componentClass = loadClass(ADVENTURE_COMPONENT);
        boolean hasLegacySerializer = RuntimeEnvironmentDetector.isClassPresent(ADVENTURE_LEGACY_SERIALIZER);
        boolean hasPlainSerializer = RuntimeEnvironmentDetector.isClassPresent(ADVENTURE_PLAIN_SERIALIZER);
        boolean hasMiniMessage = componentClass != null
                && hasLegacySerializer
                && RuntimeEnvironmentDetector.isClassPresent(ADVENTURE_MINIMESSAGE);

        boolean hasAdventureInventory = componentClass != null
                && hasLegacySerializer
                && hasMethod(Server.class, "createInventory", InventoryHolder.class, int.class, componentClass)
                && hasMethod(ItemMeta.class, "displayName", componentClass);

        boolean hasPaperChat = componentClass != null
                && hasPlainSerializer
                && RuntimeEnvironmentDetector.isClassPresent(PAPER_ASYNC_CHAT_EVENT);

        boolean hasAdventureMessaging = componentClass != null
                && hasLegacySerializer
                && hasMethod(CommandSender.class, "sendMessage", componentClass);

        return new BukkitRuntimeCapabilities(
                hasAdventureInventory,
                hasPaperChat,
                hasMiniMessage,
                hasAdventureMessaging
        );
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, BukkitRuntimeCapabilities.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError ignored) {
            return null;
        }
    }

    private static boolean hasMethod(Class<?> owner, String methodName, Class<?>... parameterTypes) {
        try {
            owner.getMethod(methodName, parameterTypes);
            return true;
        } catch (NoSuchMethodException | LinkageError ignored) {
            return false;
        }
    }
}
