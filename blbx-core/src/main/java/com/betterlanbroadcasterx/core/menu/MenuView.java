package com.betterlanbroadcasterx.core.menu;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable platform-independent snapshot of a 54-slot chest-style Control Panel view.
 *
 * <p>Future Paper adapters map {@link #size()}, {@link #title()}, and each {@link MenuEntry}'s
 * {@code slot}, {@code icon}, {@code title}, and {@code lore} directly onto a native inventory.</p>
 */
public record MenuView(
        MenuSection section,
        int size,
        int page,
        int totalPages,
        String title,
        List<MenuEntry> entries,
        PendingConfigEdit pendingEdit
) {

    public static final int DEFAULT_CHEST_SIZE = 54;

    public MenuView {
        Objects.requireNonNull(section, "section must not be null");
        if (size < 9 || size > DEFAULT_CHEST_SIZE || size % 9 != 0) {
            throw new IllegalArgumentException("size must be a multiple of 9 between 9 and 54, got: " + size);
        }
        if (page < 0 || totalPages < 1 || page >= totalPages) {
            throw new IllegalArgumentException("Invalid pagination: page=" + page + ", totalPages=" + totalPages);
        }
        Objects.requireNonNull(title, "title must not be null");
        entries = entries == null ? List.of() : List.copyOf(entries);

        Set<Integer> usedSlots = new HashSet<>();
        for (MenuEntry entry : entries) {
            if (entry.slot() >= size) {
                throw new IllegalArgumentException(
                        "Entry '" + entry.id() + "' slot " + entry.slot() + " exceeds menu size " + size + "."
                );
            }
            if (!usedSlots.add(entry.slot())) {
                throw new IllegalArgumentException("Duplicate slot " + entry.slot() + " in menu " + section + ".");
            }
        }
    }

    public Optional<MenuEntry> findEntryBySlot(int slot) {
        for (MenuEntry entry : entries) {
            if (entry.slot() == slot) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public Optional<MenuEntry> findEntryById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        for (MenuEntry entry : entries) {
            if (entry.id().equals(id)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }
}
