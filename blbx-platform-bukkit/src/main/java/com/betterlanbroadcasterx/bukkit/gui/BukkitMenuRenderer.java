package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.core.menu.MenuView;
import org.bukkit.inventory.Inventory;

import java.util.UUID;

/**
 * Renders a platform-independent {@link MenuView} into a live 54-slot Bukkit {@link Inventory}.
 *
 * <p>Standard Bukkit/Spigot servers use {@link LegacyBukkitMenuRenderer}, while Paper/Purpur/Folia
 * servers use the isolated Adventure {@code PaperAdventureMenuRenderer}.</p>
 */
@FunctionalInterface
public interface BukkitMenuRenderer {

    Inventory render(UUID ownerUuid, UUID sessionToken, MenuView view);
}
