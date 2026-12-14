package com.betterlanbroadcasterx.bukkit.compat.paper;

import com.betterlanbroadcasterx.bukkit.gui.BlbxBukkitInventoryHolder;
import com.betterlanbroadcasterx.bukkit.gui.BukkitIconMapper;
import com.betterlanbroadcasterx.bukkit.gui.BukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import com.betterlanbroadcasterx.core.ui.ControlPanelStyle;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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
 * Paper/Purpur/Folia Adventure {@link BukkitMenuRenderer} rendering 24-bit RGB {@link Component}
 * titles and item metadata. Loaded only when Paper Adventure inventory APIs are detected at runtime.
 */
public final class PaperAdventureMenuRenderer implements BukkitMenuRenderer {

    private final Server server;
    private final ServerRuntimeFlavor runtimeFlavor;
    private final ItemStackFactory itemStackFactory;

    public PaperAdventureMenuRenderer(Server server, ServerRuntimeFlavor runtimeFlavor) {
        this(server, runtimeFlavor, PaperAdventureMenuRenderer::defaultCreateItemStack);
    }

    public PaperAdventureMenuRenderer(
            Server server,
            ServerRuntimeFlavor runtimeFlavor,
            ItemStackFactory itemStackFactory
    ) {
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.runtimeFlavor = Objects.requireNonNull(runtimeFlavor, "runtimeFlavor must not be null");
        this.itemStackFactory = Objects.requireNonNull(itemStackFactory, "itemStackFactory must not be null");
    }

    @Override
    public Inventory render(UUID ownerUuid, UUID sessionToken, MenuView view) {
        Objects.requireNonNull(ownerUuid, "ownerUuid must not be null");
        Objects.requireNonNull(sessionToken, "sessionToken must not be null");
        Objects.requireNonNull(view, "view must not be null");

        BlbxBukkitInventoryHolder holder = new BlbxBukkitInventoryHolder(ownerUuid, sessionToken, view.section());
        Component inventoryTitle = Component.text(view.title(), TextColor.color(BlbxPalette.BRAND_DEEP.rgb()))
                .decoration(TextDecoration.BOLD, true);
        Inventory inventory = server.createInventory(holder, view.size(), inventoryTitle);
        holder.bindInventory(inventory);

        for (MenuEntry entry : view.entries()) {
            List<String> loreLines = enrichLoreIfNeeded(view.section(), entry);
            BlbxPalette titlePalette = ControlPanelStyle.resolveTitleColor(entry);
            String indicator = ControlPanelStyle.resolveIndicator(entry);
            ItemStack item = itemStackFactory.create(
                    BukkitIconMapper.toMaterial(entry.icon()),
                    indicator + entry.title(),
                    loreLines,
                    entry.highlighted(),
                    titlePalette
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
            TextColor titleColor = TextColor.color(titlePalette.rgb());
            Component displayName = Component.text(title, titleColor)
                    .decoration(TextDecoration.ITALIC, false)
                    .decoration(TextDecoration.BOLD, highlighted);
            meta.displayName(displayName);

            if (!loreLines.isEmpty()) {
                List<Component> loreComponents = new ArrayList<>(loreLines.size());
                for (String line : loreLines) {
                    loreComponents.add(formatLoreComponent(line));
                }
                meta.lore(loreComponents);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static Component formatLoreComponent(String line) {
        if (line == null || line.isBlank()) {
            return Component.empty();
        }
        if (line.indexOf('\u00A7') >= 0) {
            return LegacyComponentSerializer.legacySection().deserialize(line)
                    .decoration(TextDecoration.ITALIC, false);
        }
        int colon = line.indexOf(':');
        if (colon > 0 && colon < line.length() - 1) {
            String key = line.substring(0, colon + 1);
            String value = line.substring(colon + 1);
            return Component.text(key, TextColor.color(BlbxPalette.TEXT_MUTED.rgb()))
                    .append(Component.text(value, TextColor.color(BlbxPalette.TEXT_PRIMARY.rgb())))
                    .decoration(TextDecoration.ITALIC, false);
        }
        return Component.text(line, TextColor.color(BlbxPalette.TEXT_MUTED.rgb()))
                .decoration(TextDecoration.ITALIC, false);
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
