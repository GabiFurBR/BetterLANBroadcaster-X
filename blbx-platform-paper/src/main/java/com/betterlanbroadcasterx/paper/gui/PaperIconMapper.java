package com.betterlanbroadcasterx.paper.gui;

import com.betterlanbroadcasterx.core.menu.MenuIcon;
import org.bukkit.Material;

import java.util.Objects;

/**
 * Maps semantic core {@link MenuIcon} identifiers to universally available Bukkit/Paper
 * {@link Material} constants compatible with Minecraft 1.20.4 through 1.21+.
 */
public final class PaperIconMapper {

    private PaperIconMapper() {
    }

    public static Material toMaterial(MenuIcon icon) {
        Objects.requireNonNull(icon, "icon must not be null");
        return switch (icon) {
            case STATUS_RUNNING -> Material.LIME_WOOL;
            case STATUS_STOPPED -> Material.RED_WOOL;
            case STATUS_FAILED -> Material.ORANGE_WOOL;
            case TOGGLE_ON -> Material.LIME_DYE;
            case TOGGLE_OFF -> Material.GRAY_DYE;
            case CLOCK -> Material.CLOCK;
            case NETWORK -> Material.COMPASS;
            case INTERFACE_ACTIVE -> Material.EMERALD;
            case INTERFACE_EXCLUDED -> Material.BARRIER;
            case INTERFACE_INACTIVE -> Material.COAL;
            case PROTOCOL -> Material.BEACON;
            case MOTD -> Material.OAK_SIGN;
            case LANGUAGE -> Material.BOOK;
            case DIAGNOSTICS -> Material.REDSTONE_TORCH;
            case INFO -> Material.PAPER;
            case CONFIRM -> Material.EMERALD_BLOCK;
            case CANCEL -> Material.REDSTONE_BLOCK;
            case BACK -> Material.ARROW;
            case SAVE -> Material.WRITABLE_BOOK;
            case RELOAD -> Material.EXPERIENCE_BOTTLE;
            case WARNING -> Material.TRIPWIRE_HOOK;
            case PREV_PAGE, NEXT_PAGE -> Material.ARROW;
        };
    }
}
