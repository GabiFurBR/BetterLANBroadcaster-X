package com.betterlanbroadcasterx.bukkit.gui;

import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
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
 * Pure Bukkit/Spigot 54-slot {@link BukkitMenuRenderer} using standard legacy-section ({@code §})
 * inventory titles and item metadata with zero Paper or Adventure dependencies.
 */
public final class LegacyBukkitMenuRenderer implements BukkitMenuRenderer {

    private final Server server;
    private final ServerRuntimeFlavor runtimeFlavor;
    private final ItemStackFactory itemStackFactory;

    public LegacyBukkitMenuRenderer(Server server, ServerRuntimeFlavor runtimeFlavor) {
        this(server, runtimeFlavor, LegacyBukkitMenuRenderer::defaultCreateItemStack);
    }

    public LegacyBukkitMenuRenderer(
            Server server,
            ServerRuntimeFlavor runtimeFlavor,
            ItemStackFactory itemStackFactory
    ) {
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.runtimeFlavor = Objects.requireNonNull(runtimeFlavor, "runtimeFlavor must not be null");
        this.itemStackFactory = Objects.requireNonNull(itemStackFactory, "itemStackFactory must not be null");
    }

    @Override
    @SuppressWarnings("deprecation") // Required for binary compatibility with Bukkit/Spigot 1.18+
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
            enriched.add("Platform: " + runtimeFlavor.displayName());
            enriched.add("Server: " + safeServerVersion());
            enriched.add("Java: " + System.getProperty("java.version", "unknown"));
            if (runtimeFlavor.isFolia()) {
                enriched.add("Folia: Experimental (initial homologation on 1.21.11)");
            }
            return List.copyOf(enriched);
        }
        return entry.lore();
    }

    private String safeServerVersion() {
        String version = server.getVersion();
        return (version == null || version.isBlank()) ? server.getName() : version;
    }

    @SuppressWarnings("deprecation") // Required for binary compatibility with Bukkit/Spigot 1.18+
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
