package com.betterlanbroadcasterx.core.ui;

import com.betterlanbroadcasterx.core.BlbxIdentity;

/**
 * Centralized semantic color system for BetterLANBroadcasterX (BLBX).
 *
 * <p>Derived directly from the official BLBX logo ({@code #000414} midnight navy backdrop,
 * {@code #1D2B43} steel slate emblem, {@code #84CDD5} signal cyan broadcast waves), extended with
 * restrained semantic status colors for consistent hierarchy across terminal banners, commands,
 * chat Control Panels, and 54-slot inventory GUIs.</p>
 *
 * <p>100% platform-agnostic: exposes 24-bit RGB, hex, ANSI truecolor/16-color escapes, and legacy
 * Minecraft section codes ({@code §}) without importing any Minecraft or Adventure API.</p>
 */
public enum BlbxPalette {

    /** Signal Cyan — primary brand color from the logo's broadcast arcs (#84CDD5). */
    BRAND_PRIMARY(0x84CDD5, "\u001B[96m", "§b"),

    /** Steel Slate — secondary brand color lifted from logo #1D2B43 for dark-UI legibility (#5D7FA3). */
    BRAND_SECONDARY(0x5D7FA3, "\u001B[36m", "§3"),

    /** Ice Mist — crisp highlight for brand subtitles, commands, and emphasized values (#C9EEF2). */
    BRAND_ACCENT(0xC9EEF2, "\u001B[97m", "§f"),

    /** Deep Steel — subtle structural frame & divider tone from logo body (#1D2B43). */
    BRAND_DEEP(0x1D2B43, "\u001B[90m", "§8"),

    /** Crisp Silver — high-contrast primary text on dark surfaces (#E4ECF2). */
    TEXT_PRIMARY(0xE4ECF2, "\u001B[37m", "§f"),

    /** Cool Slate — muted secondary descriptions, metadata labels, and disabled states (#8B9BB0). */
    TEXT_MUTED(0x8B9BB0, "\u001B[90m", "§7"),

    /** Emerald Signal — active broadcasting, loaded subsystems, confirmed/save actions (#4ADE80). */
    STATUS_SUCCESS(0x4ADE80, "\u001B[92m", "§a"),

    /** Amber Gold — warnings, transitional states, experimental notices, confirmations (#FBBF24). */
    STATUS_WARNING(0xFBBF24, "\u001B[93m", "§e"),

    /** Coral Red — stopped/failed states, excluded interfaces, errors, destructive/cancel (#F87171). */
    STATUS_ERROR(0xF87171, "\u001B[91m", "§c"),

    /** Sky Ice — neutral informational badges and diagnostic metadata (#67E8F9). */
    STATUS_INFO(0x67E8F9, "\u001B[36m", "§3");

    public static final String LEGACY_RESET = "§r";
    public static final String LEGACY_BOLD = "§l";
    public static final String ANSI_RESET = "\u001B[0m";
    public static final String ANSI_BOLD = "\u001B[1m";

    private final int rgb;
    private final String hex;
    private final String ansiTrueColor;
    private final String ansi16;
    private final String legacyCode;

    BlbxPalette(int rgb, String ansi16, String legacyCode) {
        this.rgb = rgb;
        this.hex = String.format("#%06X", rgb);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        this.ansiTrueColor = "\u001B[38;2;" + r + ";" + g + ";" + b + "m";
        this.ansi16 = ansi16;
        this.legacyCode = legacyCode;
    }

    public int rgb() {
        return rgb;
    }

    public int red() {
        return (rgb >> 16) & 0xFF;
    }

    public int green() {
        return (rgb >> 8) & 0xFF;
    }

    public int blue() {
        return rgb & 0xFF;
    }

    public String hex() {
        return hex;
    }

    public String ansiTrueColor() {
        return ansiTrueColor;
    }

    public String ansi16() {
        return ansi16;
    }

    public String legacyCode() {
        return legacyCode;
    }

    /**
     * Standardized branded chat/console badge: {@code §3[§b§lBLBX§3] §r}.
     */
    public static String brandBadge() {
        return BRAND_SECONDARY.legacyCode + "[" + BRAND_PRIMARY.legacyCode + LEGACY_BOLD
                + BlbxIdentity.ABBREVIATION + LEGACY_RESET + BRAND_SECONDARY.legacyCode + "] " + LEGACY_RESET;
    }

    /**
     * Strips Minecraft legacy section formatting codes ({@code §x}) for plain-text comparison or logging.
     */
    public static String stripLegacyFormatting(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\u00A7' && i + 1 < input.length()) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
