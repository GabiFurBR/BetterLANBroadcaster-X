package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import com.betterlanbroadcasterx.core.ui.ControlPanelStyle;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Renders an immutable core {@link MenuView} into a standard 54-slot Bukkit/Spigot {@link Inventory}
 * styled with {@link BlbxPalette} and {@link ControlPanelStyle} (zero Paper/Adventure dependencies).
 */
public final class BukkitMenuRenderer {

    private final Server server;
    private final ItemStackFactory itemStackFactory;

    public BukkitMenuRenderer(Server server) {
        this(server, BukkitMenuRenderer::defaultCreateItemStack);
    }

    public BukkitMenuRenderer(Server server, ItemStackFactory itemStackFactory) {
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.itemStackFactory = Objects.requireNonNull(itemStackFactory, "itemStackFactory must not be null");
    }

    public Inventory render(UUID ownerUuid, UUID sessionToken, MenuView view) {
        Objects.requireNonNull(ownerUuid, "ownerUuid must not be null");
        Objects.requireNonNull(sessionToken, "sessionToken must not be null");
        Objects.requireNonNull(view, "view must not be null");

        BlbxBukkitInventoryHolder holder = new BlbxBukkitInventoryHolder(ownerUuid, sessionToken, view.section());
        String styledTitle = BlbxPalette.BRAND_SECONDARY.legacyCode() + BlbxPalette.LEGACY_BOLD + view.title();
        Inventory inventory = server.createInventory(holder, view.size(), styledTitle);
        holder.bindInventory(inventory);

        for (MenuEntry entry : view.entries()) {
            List<String> loreLines = enrichLoreIfNeeded(view.section(), entry);
            BlbxPalette palette = ControlPanelStyle.resolveTitleColor(entry);
            String indicator = ControlPanelStyle.resolveIndicator(entry);
            ItemStack item = itemStackFactory.create(
                    BukkitIconMapper.toMaterial(entry.icon()),
                    indicator + entry.title(),
                    loreLines,
                    entry.highlighted(),
                    palette
            );
            inventory.setItem(entry.slot(), item);
        }
        return inventory;
    }

    private List<String> enrichLoreIfNeeded(MenuSection section, MenuEntry entry) {
        if (section == MenuSection.INFORMATION && "info.about".equals(entry.id())) {
            List<String> enriched = new ArrayList<>(entry.lore());
            enriched.add("Platform: Bukkit/Spigot");
            enriched.add("Server: " + safeServerVersion());
            enriched.add("Java: " + System.getProperty("java.version", "unknown"));
            return List.copyOf(enriched);
        }
        return entry.lore();
    }

    private String safeServerVersion() {
        String version = server.getVersion();
        return (version == null || version.isBlank()) ? server.getName() : version;
    }

    private static ItemStack defaultCreateItemStack(
            Material material,
            String title,
            List<String> loreLines,
            boolean highlighted,
            BlbxPalette titlePalette
    ) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            String formattedTitle = titlePalette.legacyCode()
                    + (highlighted ? BlbxPalette.LEGACY_BOLD : "")
                    + title;
            meta.setDisplayName(formattedTitle);
            if (!loreLines.isEmpty()) {
                List<String> formattedLore = new ArrayList<>(loreLines.size());
                for (String line : loreLines) {
                    formattedLore.add(ControlPanelStyle.formatLoreLineLegacy(line));
                }
                meta.setLore(formattedLore);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @FunctionalInterface
    public interface ItemStackFactory {
        ItemStack create(
                Material material,
                String title,
                List<String> loreLines,
                boolean highlighted,
                BlbxPalette titlePalette
        );
    }
}
