package com.betterlanbroadcasterx.core.ui;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Renders the unified, always-English BetterLANBroadcasterX terminal startup, failure, and shutdown
 * banners across every supported platform adapter.
 *
 * <p>Uses {@link BlbxPalette} and {@link TerminalCapabilities} to produce crisp ANSI-styled Unicode
 * frames when supported and clean plain-text ASCII frames in legacy or log-parsed environments.</p>
 */
public final class TerminalBannerRenderer {

    static final int INNER_WIDTH = 62;
    private static final int KEY_COLUMN_WIDTH = 15;
    private static final int BLOCK_LEFT_MARGIN = 12;

    private final TerminalCapabilities capabilities;

    public TerminalBannerRenderer() {
        this(TerminalCapabilities.detect());
    }

    public TerminalBannerRenderer(TerminalCapabilities capabilities) {
        this.capabilities = Objects.requireNonNull(capabilities, "capabilities must not be null");
    }

    /**
     * Renders the startup banner AFTER initialization succeeds. Always in English.
     */
    public List<String> renderStartup(StartupBannerInfo info) {
        Objects.requireNonNull(info, "info must not be null");
        BoxChars box = BoxChars.of(capabilities.unicodeBoxEnabled());
        List<String> lines = new ArrayList<>();

        lines.add(borderLine(box.topLeft, box.horizontal, box.topRight, BlbxPalette.BRAND_SECONDARY));
        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));
        lines.add(centeredRow(box, BlbxIdentity.NAME, BlbxPalette.BRAND_PRIMARY, true, BlbxPalette.BRAND_SECONDARY));
        lines.add(centeredRow(box, BlbxIdentity.SLOGAN.toUpperCase(java.util.Locale.ROOT), BlbxPalette.TEXT_MUTED, false, BlbxPalette.BRAND_SECONDARY));
        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));
        lines.add(sectionDividerRow(box, "Environment", BlbxPalette.BRAND_SECONDARY));
        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));

        lines.add(keyValueRow(box, "Version", info.version(), BlbxPalette.BRAND_ACCENT, BlbxPalette.BRAND_SECONDARY));
        lines.add(keyValueRow(box, "Platform", info.platform(), BlbxPalette.BRAND_PRIMARY, BlbxPalette.BRAND_SECONDARY));
        if (info.serverVersion() != null && !info.serverVersion().isBlank()) {
            lines.add(keyValueRow(box, "Server", truncate(info.serverVersion(), 34), BlbxPalette.TEXT_PRIMARY, BlbxPalette.BRAND_SECONDARY));
        }
        lines.add(keyValueRow(box, "Java", info.javaVersion(), BlbxPalette.TEXT_PRIMARY, BlbxPalette.BRAND_SECONDARY));
        lines.add(keyValueRow(box, "Language", formatLocaleEnglish(info.activeLocale()), BlbxPalette.TEXT_PRIMARY, BlbxPalette.BRAND_SECONDARY));

        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));
        lines.add(sectionDividerRow(box, "Subsystems", BlbxPalette.BRAND_SECONDARY));
        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));

        lines.add(statusRow(box, "Core", SubsystemState.OK, "Loaded", BlbxPalette.BRAND_SECONDARY));
        lines.add(statusRow(box, "Configuration", SubsystemState.OK, "Loaded", BlbxPalette.BRAND_SECONDARY));
        lines.add(statusRow(box, "Localization", info.localizationState(), info.localizationDetail(), BlbxPalette.BRAND_SECONDARY));
        lines.add(statusRow(box, "Network", info.networkState(), info.networkDetail(), BlbxPalette.BRAND_SECONDARY));
        if (info.experimentalNotice() != null && !info.experimentalNotice().isBlank()) {
            lines.add(statusRow(box, "Runtime Mode", SubsystemState.WARN, info.experimentalNotice(), BlbxPalette.BRAND_SECONDARY));
        }

        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));
        String completeGlyph = capabilities.unicodeBoxEnabled() ? "● " : "* ";
        lines.add(centeredRow(box, completeGlyph + "Initialization complete", BlbxPalette.STATUS_SUCCESS, true, BlbxPalette.BRAND_SECONDARY));
        lines.add(emptyRow(box, BlbxPalette.BRAND_SECONDARY));
        lines.add(borderLine(box.bottomLeft, box.horizontal, box.bottomRight, BlbxPalette.BRAND_SECONDARY));
        return List.copyOf(lines);
    }

    /**
     * Renders a visually distinct failure banner when initialization fails and resources were rolled back.
     */
    public List<String> renderStartupFailure(String version, String platform, String reason) {
        BoxChars box = BoxChars.of(capabilities.unicodeBoxEnabled());
        String safeVersion = (version == null || version.isBlank()) ? "unknown" : version;
        String safePlatform = (platform == null || platform.isBlank()) ? "Unknown" : platform;
        String safeReason = (reason == null || reason.isBlank()) ? "Unexpected initialization error" : reason;

        List<String> lines = new ArrayList<>();
        lines.add(borderLine(box.topLeft, box.horizontal, box.topRight, BlbxPalette.STATUS_ERROR));
        lines.add(emptyRow(box, BlbxPalette.STATUS_ERROR));
        lines.add(centeredRow(box, BlbxIdentity.NAME, BlbxPalette.BRAND_PRIMARY, true, BlbxPalette.STATUS_ERROR));
        String failGlyph = capabilities.unicodeBoxEnabled() ? "✖ " : "X ";
        lines.add(centeredRow(box, failGlyph + "Initialization failed", BlbxPalette.STATUS_ERROR, true, BlbxPalette.STATUS_ERROR));
        lines.add(emptyRow(box, BlbxPalette.STATUS_ERROR));
        lines.add(keyValueRow(box, "Version", safeVersion, BlbxPalette.TEXT_PRIMARY, BlbxPalette.STATUS_ERROR));
        lines.add(keyValueRow(box, "Platform", safePlatform, BlbxPalette.TEXT_PRIMARY, BlbxPalette.STATUS_ERROR));
        lines.add(keyValueRow(box, "Reason", truncate(safeReason, 34), BlbxPalette.STATUS_ERROR, BlbxPalette.STATUS_ERROR));
        lines.add(statusRow(box, "Recovery", SubsystemState.WARN, "Rolled back cleanly (inactive)", BlbxPalette.STATUS_ERROR));
        lines.add(emptyRow(box, BlbxPalette.STATUS_ERROR));
        lines.add(borderLine(box.bottomLeft, box.horizontal, box.bottomRight, BlbxPalette.STATUS_ERROR));
        return List.copyOf(lines);
    }

    /**
     * Renders a concise, branded shutdown notice in English.
     */
    public List<String> renderShutdown(String version, String platform) {
        BoxChars box = BoxChars.of(capabilities.unicodeBoxEnabled());
        String safeVersion = (version == null || version.isBlank()) ? "unknown" : version;
        String safePlatform = (platform == null || platform.isBlank()) ? "Unknown" : platform;
        String dot = capabilities.unicodeBoxEnabled() ? "● " : "* ";

        List<String> lines = new ArrayList<>();
        lines.add(borderLine(box.topLeft, box.horizontal, box.topRight, BlbxPalette.BRAND_SECONDARY));
        lines.add(centeredRow(
                box,
                BlbxIdentity.NAME + " v" + safeVersion + " (" + safePlatform + ")",
                BlbxPalette.BRAND_PRIMARY,
                true,
                BlbxPalette.BRAND_SECONDARY
        ));
        lines.add(centeredRow(
                box,
                dot + "Broadcaster stopped and resources released",
                BlbxPalette.TEXT_MUTED,
                false,
                BlbxPalette.BRAND_SECONDARY
        ));
        lines.add(borderLine(box.bottomLeft, box.horizontal, box.bottomRight, BlbxPalette.BRAND_SECONDARY));
        return List.copyOf(lines);
    }

    /**
     * Emits rendered banner lines through {@code logger} without breaking per-line log parsers.
     */
    public static void emit(BlbxLogger logger, List<String> lines, boolean error) {
        Objects.requireNonNull(logger, "logger must not be null");
        Objects.requireNonNull(lines, "lines must not be null");
        for (String line : lines) {
            if (error) {
                logger.error(line);
            } else {
                logger.info(line);
            }
        }
    }

    private String borderLine(char left, char fill, char right, BlbxPalette frameColor) {
        return paint(frameColor, false, left + repeat(fill, INNER_WIDTH) + right);
    }

    private String emptyRow(BoxChars box, BlbxPalette frameColor) {
        return frameEdge(box.vertical, frameColor) + repeat(' ', INNER_WIDTH) + frameEdge(box.vertical, frameColor);
    }

    private String centeredRow(
            BoxChars box,
            String text,
            BlbxPalette textColor,
            boolean bold,
            BlbxPalette frameColor
    ) {
        String clipped = truncate(text, INNER_WIDTH - 2);
        int padding = INNER_WIDTH - clipped.length();
        int leftPad = padding / 2;
        int rightPad = padding - leftPad;
        return frameEdge(box.vertical, frameColor)
                + repeat(' ', leftPad)
                + paint(textColor, bold, clipped)
                + repeat(' ', rightPad)
                + frameEdge(box.vertical, frameColor);
    }

    private String sectionDividerRow(BoxChars box, String label, BlbxPalette frameColor) {
        String title = " " + label + " ";
        int available = INNER_WIDTH - 2 - title.length();
        int leftFill = Math.max(2, available / 2);
        int rightFill = Math.max(2, available - leftFill);
        String leftBar = repeat(box.horizontal, leftFill);
        String rightBar = repeat(box.horizontal, rightFill);
        return frameEdge(box.vertical, frameColor)
                + " "
                + paint(BlbxPalette.BRAND_DEEP, false, leftBar)
                + paint(BlbxPalette.BRAND_SECONDARY, true, title)
                + paint(BlbxPalette.BRAND_DEEP, false, rightBar)
                + " "
                + frameEdge(box.vertical, frameColor);
    }

    private String keyValueRow(
            BoxChars box,
            String label,
            String value,
            BlbxPalette valueColor,
            BlbxPalette frameColor
    ) {
        String paddedLabel = padRight(label, KEY_COLUMN_WIDTH);
        int maxValueLen = INNER_WIDTH - BLOCK_LEFT_MARGIN - KEY_COLUMN_WIDTH - 1;
        String clippedValue = truncate(value == null ? "" : value, maxValueLen);
        int trailing = INNER_WIDTH - BLOCK_LEFT_MARGIN - KEY_COLUMN_WIDTH - clippedValue.length();
        return frameEdge(box.vertical, frameColor)
                + repeat(' ', BLOCK_LEFT_MARGIN)
                + paint(BlbxPalette.TEXT_MUTED, false, paddedLabel)
                + paint(valueColor, false, clippedValue)
                + repeat(' ', Math.max(0, trailing))
                + frameEdge(box.vertical, frameColor);
    }

    private String statusRow(
            BoxChars box,
            String label,
            SubsystemState state,
            String detail,
            BlbxPalette frameColor
    ) {
        String glyph = state.glyph(capabilities.unicodeBoxEnabled());
        String paddedLabel = padRight(label, KEY_COLUMN_WIDTH);
        int maxDetailLen = INNER_WIDTH - BLOCK_LEFT_MARGIN - KEY_COLUMN_WIDTH - glyph.length() - 2;
        String clippedDetail = truncate(detail == null ? "" : detail, maxDetailLen);
        int trailing = INNER_WIDTH - BLOCK_LEFT_MARGIN - KEY_COLUMN_WIDTH - glyph.length() - 1 - clippedDetail.length();
        return frameEdge(box.vertical, frameColor)
                + repeat(' ', BLOCK_LEFT_MARGIN)
                + paint(BlbxPalette.TEXT_MUTED, false, paddedLabel)
                + paint(state.color(), true, glyph)
                + " "
                + paint(state.detailColor(), false, clippedDetail)
                + repeat(' ', Math.max(0, trailing))
                + frameEdge(box.vertical, frameColor);
    }

    private String frameEdge(char edge, BlbxPalette frameColor) {
        return paint(frameColor, false, String.valueOf(edge));
    }

    private String paint(BlbxPalette color, boolean bold, String text) {
        if (!capabilities.ansiEnabled()) {
            return text;
        }
        String prefix = (bold ? capabilities.bold() : "") + capabilities.color(color);
        return prefix + text + capabilities.reset();
    }

    private static String formatLocaleEnglish(SupportedLocale locale) {
        if (locale == null) {
            return "English (US) [en-US]";
        }
        return locale.englishName() + " [" + locale.code() + "]";
    }

    private static String padRight(String text, int width) {
        if (text.length() >= width) {
            return text.substring(0, width);
        }
        return text + repeat(' ', width - text.length());
    }

    private static String truncate(String text, int maxLen) {
        if (text == null || maxLen <= 0) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        if (maxLen <= 3) {
            return text.substring(0, maxLen);
        }
        return text.substring(0, maxLen - 3) + "...";
    }

    private static String repeat(char ch, int count) {
        if (count <= 0) {
            return "";
        }
        return String.valueOf(ch).repeat(count);
    }

    public enum SubsystemState {
        OK(BlbxPalette.STATUS_SUCCESS, BlbxPalette.TEXT_PRIMARY, "●", "*"),
        READY(BlbxPalette.BRAND_PRIMARY, BlbxPalette.TEXT_PRIMARY, "●", "*"),
        WARN(BlbxPalette.STATUS_WARNING, BlbxPalette.STATUS_WARNING, "▲", "!"),
        FAIL(BlbxPalette.STATUS_ERROR, BlbxPalette.STATUS_ERROR, "✖", "X");

        private final BlbxPalette color;
        private final BlbxPalette detailColor;
        private final String unicodeGlyph;
        private final String asciiGlyph;

        SubsystemState(BlbxPalette color, BlbxPalette detailColor, String unicodeGlyph, String asciiGlyph) {
            this.color = color;
            this.detailColor = detailColor;
            this.unicodeGlyph = unicodeGlyph;
            this.asciiGlyph = asciiGlyph;
        }

        public BlbxPalette color() {
            return color;
        }

        public BlbxPalette detailColor() {
            return detailColor;
        }

        public String glyph(boolean unicode) {
            return unicode ? unicodeGlyph : asciiGlyph;
        }
    }

    public record StartupBannerInfo(
            String version,
            String platform,
            String serverVersion,
            String javaVersion,
            SupportedLocale activeLocale,
            SubsystemState localizationState,
            String localizationDetail,
            SubsystemState networkState,
            String networkDetail,
            String experimentalNotice
    ) {
        public static StartupBannerInfo of(
                String version,
                String platform,
                String serverVersion,
                SupportedLocale activeLocale,
                boolean translationWarnings,
                boolean autoBroadcastEnabled,
                int boundPort,
                String experimentalNotice
        ) {
            SubsystemState locState = translationWarnings ? SubsystemState.WARN : SubsystemState.OK;
            String locDetail = translationWarnings ? "Loaded with warnings" : "Loaded (18 locales)";

            SubsystemState netState = autoBroadcastEnabled ? SubsystemState.OK : SubsystemState.READY;
            String portSuffix = boundPort > 0 ? " (port " + boundPort + ")" : "";
            String netDetail = autoBroadcastEnabled
                    ? "Broadcasting" + portSuffix
                    : "Off — run /blb start" + portSuffix;

            return new StartupBannerInfo(
                    version != null ? version : "unknown",
                    platform != null ? platform : "Unknown",
                    serverVersion,
                    System.getProperty("java.version", "unknown"),
                    activeLocale != null ? activeLocale : SupportedLocale.DEFAULT,
                    locState,
                    locDetail,
                    netState,
                    netDetail,
                    experimentalNotice
            );
        }
    }

    private record BoxChars(char topLeft, char topRight, char bottomLeft, char bottomRight, char horizontal, char vertical) {
        static BoxChars of(boolean unicode) {
            return unicode
                    ? new BoxChars('╭', '╮', '╰', '╯', '─', '│')
                    : new BoxChars('+', '+', '+', '+', '-', '|');
        }
    }
}
