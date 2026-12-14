package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.core.menu.MenuSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.Objects;
import java.util.UUID;

/**
 * Dedicated {@link InventoryHolder} identifying BetterLANBroadcasterX Bukkit/Spigot GUI menus.
 */
public final class BlbxBukkitInventoryHolder implements InventoryHolder {

    private final UUID ownerUuid;
    private final UUID sessionToken;
    private final MenuSection section;
    private Inventory inventory;

    public BlbxBukkitInventoryHolder(UUID ownerUuid, UUID sessionToken, MenuSection section) {
        this.ownerUuid = Objects.requireNonNull(ownerUuid, "ownerUuid must not be null");
        this.sessionToken = Objects.requireNonNull(sessionToken, "sessionToken must not be null");
        this.section = Objects.requireNonNull(section, "section must not be null");
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public UUID sessionToken() {
        return sessionToken;
    }

    public MenuSection section() {
        return section;
    }

    public void bindInventory(Inventory inventory) {
        this.inventory = Objects.requireNonNull(inventory, "inventory must not be null");
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
