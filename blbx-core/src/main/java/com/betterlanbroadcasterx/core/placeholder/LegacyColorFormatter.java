package com.betterlanbroadcasterx.core.placeholder;

/**
 * Pure-Java utility for translating legacy ampersand color/formatting codes ({@code &a}, {@code &l}, etc.)
 * into Minecraft section codes ({@code §a}, {@code §l}) and detecting MiniMessage-style tags.
 *
 * <p>Shared across all platform adapters without coupling {@code blbx-core} to Adventure or Bukkit.</p>
 */
public final class LegacyColorFormatter {

    public static final char SECTION_SIGN = '\u00A7';

    private LegacyColorFormatter() {
    }

    /**
     * Translates valid legacy {@code &} formatting codes ({@code 0-9, a-f, k-o, r}, case-insensitive)
     * into lowercase {@code §} codes while leaving all other ampersands intact.
     */
    public static String translateAmpersandCodes(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (current == '&' && index + 1 < text.length() && isLegacyCode(text.charAt(index + 1))) {
                result.append(SECTION_SIGN).append(Character.toLowerCase(text.charAt(index + 1)));
                index++;
                continue;
            }
            result.append(current);
        }
        return result.toString();
    }

    /**
     * Heuristic check for MiniMessage-style tags ({@code <tag>}) so Adventure-capable adapters
     * can parse MiniMessage only when tags are present.
     */
    public static boolean containsMiniMessageTag(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        int open = text.indexOf('<');
        return open >= 0 && text.indexOf('>', open + 1) > open;
    }

    private static boolean isLegacyCode(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F')
                || c == 'k' || c == 'K'
                || c == 'l' || c == 'L'
                || c == 'm' || c == 'M'
                || c == 'n' || c == 'N'
                || c == 'o' || c == 'O'
                || c == 'r' || c == 'R';
    }
}
