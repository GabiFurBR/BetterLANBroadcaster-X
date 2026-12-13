package com.betterlanbroadcasterx.core.menu;

import java.util.List;
import java.util.Objects;

/**
 * Immutable slot entry within a platform-independent {@link MenuView}.
 */
public record MenuEntry(
        int slot,
        String id,
        MenuIcon icon,
        String title,
        List<String> lore,
        MenuAction action,
        boolean highlighted,
        boolean enabled
) {

    public static final int MAX_CHEST_SLOTS = 54;

    public MenuEntry {
        if (slot < 0 || slot >= MAX_CHEST_SLOTS) {
            throw new IllegalArgumentException("slot must be between 0 and 53, got: " + slot);
        }
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be null or blank.");
        }
        Objects.requireNonNull(icon, "icon must not be null");
        Objects.requireNonNull(title, "title must not be null");
        lore = lore == null ? List.of() : List.copyOf(lore);
        action = action == null ? MenuAction.none() : action;
    }
}
