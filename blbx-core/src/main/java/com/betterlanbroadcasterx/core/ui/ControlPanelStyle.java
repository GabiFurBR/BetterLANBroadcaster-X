package com.betterlanbroadcasterx.core.ui;

import com.betterlanbroadcasterx.core.menu.MenuActionType;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuIcon;

import java.util.Objects;

/**
 * Centralized semantic presentation rules for {@link MenuEntry} items across all 5 platform
 * Control Panel renderers (Paper, Bukkit/Spigot, Velocity, BungeeCord/Waterfall, and Sponge).
 *
 * <p>Eliminates ad-hoc magic colors across platform adapters and ensures identical visual meaning
 * for active states, warnings, confirmations, navigation, destructive actions, and disabled items.</p>
 */
public final class ControlPanelStyle {

    private ControlPanelStyle() {
    }

    /**
     * Resolves the semantic {@link BlbxPalette} color for a {@link MenuEntry}'s title.
     */
    public static BlbxPalette resolveTitleColor(MenuEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        if (!entry.enabled()) {
            return BlbxPalette.TEXT_MUTED;
        }
        if (entry.highlighted()) {
            return switch (entry.icon()) {
                case CONFIRM -> BlbxPalette.STATUS_WARNING;
                case INTERFACE_EXCLUDED -> BlbxPalette.STATUS_ERROR;
                default -> BlbxPalette.STATUS_SUCCESS;
            };
        }
        MenuActionType actionType = entry.action().type();
        if (actionType == MenuActionType.CLOSE || actionType == MenuActionType.CANCEL_PENDING_EDIT) {
            return BlbxPalette.STATUS_ERROR;
        }
        if (actionType == MenuActionType.CONFIRM_PENDING_EDIT) {
            return BlbxPalette.STATUS_WARNING;
        }
        if (actionType == MenuActionType.SAVE_PENDING_EDIT) {
            return BlbxPalette.STATUS_SUCCESS;
        }
        return switch (entry.icon()) {
            case STATUS_RUNNING, INTERFACE_ACTIVE, TOGGLE_ON, SAVE -> BlbxPalette.STATUS_SUCCESS;
            case STATUS_STOPPED, STATUS_FAILED, INTERFACE_EXCLUDED, CANCEL -> BlbxPalette.STATUS_ERROR;
            case WARNING, CONFIRM -> BlbxPalette.STATUS_WARNING;
            case BACK, PREV_PAGE, NEXT_PAGE -> BlbxPalette.BRAND_SECONDARY;
            case INFO, PROTOCOL, DIAGNOSTICS -> BlbxPalette.STATUS_INFO;
            case TOGGLE_OFF, INTERFACE_INACTIVE -> BlbxPalette.TEXT_MUTED;
            default -> BlbxPalette.BRAND_PRIMARY;
        };
    }

    /**
     * Resolves a concise, non-cluttering visual indicator glyph for a {@link MenuEntry}.
     */
    public static String resolveIndicator(MenuEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        if (!entry.enabled()) {
            return "○ ";
        }
        MenuActionType type = entry.action().type();
        return switch (type) {
            case CLOSE, CANCEL_PENDING_EDIT -> "✖ ";
            case CONFIRM_PENDING_EDIT -> "▲ ";
            case SAVE_PENDING_EDIT -> "✓ ";
            case CHANGE_PAGE -> entry.icon() == MenuIcon.PREV_PAGE ? "« " : "» ";
            case NAVIGATE -> entry.icon() == MenuIcon.BACK ? "« " : "▸ ";
            case TOGGLE_BROADCAST -> entry.highlighted() ? "● " : "○ ";
            case RELOAD_ALL -> "↻ ";
            case REQUEST_TEXT_INPUT -> "✎ ";
            case STAGE_EDIT -> entry.highlighted() ? "● " : "○ ";
            case NONE -> entry.icon() == MenuIcon.WARNING ? "▲ " : "• ";
        };
    }

    /**
     * Formats an entry's lore line with clean label/value color separation using legacy section codes.
     */
    public static String formatLoreLineLegacy(String line) {
        if (line == null || line.isBlank()) {
            return "";
        }
        // Preserve already-styled lines (e.g., user MOTD previews or pre-formatted core lines)
        if (line.indexOf('\u00A7') >= 0) {
            return line;
        }
        int colon = line.indexOf(':');
        if (colon > 0 && colon < line.length() - 1) {
            String key = line.substring(0, colon + 1);
            String val = line.substring(colon + 1);
            return BlbxPalette.TEXT_MUTED.legacyCode() + key + BlbxPalette.TEXT_PRIMARY.legacyCode() + val;
        }
        return BlbxPalette.TEXT_MUTED.legacyCode() + line;
    }
}
