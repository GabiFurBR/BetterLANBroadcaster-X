package com.betterlanbroadcasterx.paper.gui;

import com.betterlanbroadcasterx.core.menu.MenuSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.Objects;
import java.util.UUID;

/**
 * Custom {@link InventoryHolder} uniquely identifying BLBX Control Panel inventories without
 * relying on inventory title matching.
 */
public final class BlbxInventoryHolder implements InventoryHolder {

    private final UUID ownerUuid;
    private final UUID sessionToken;
    private final MenuSection section;
    private Inventory inventory;

    public BlbxInventoryHolder(UUID ownerUuid, UUID sessionToken, MenuSection section) {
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

    void bindInventory(Inventory inventory) {
        this.inventory = Objects.requireNonNull(inventory, "inventory must not be null");
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
