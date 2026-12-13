package com.betterlanbroadcasterx.core.ui;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Safe, dependency-free terminal capability detector for ANSI colors and Unicode box drawing.
 *
 * <p>Respects the {@code NO_COLOR} standard, explicit {@code blbx.ansi} system property overrides,
 * non-interactive/dumb terminals, and Windows/POSIX environments so terminal branding never breaks
 * log parsers or produces garbled escape codes.</p>
 */
public record TerminalCapabilities(
        boolean ansiEnabled,
        boolean trueColorEnabled,
        boolean unicodeBoxEnabled
) {

    public static final TerminalCapabilities PLAIN_ASCII = new TerminalCapabilities(false, false, false);
    public static final TerminalCapabilities PLAIN_UNICODE = new TerminalCapabilities(false, false, true);
    public static final TerminalCapabilities ANSI_16_UNICODE = new TerminalCapabilities(true, false, true);
    public static final TerminalCapabilities TRUECOLOR_UNICODE = new TerminalCapabilities(true, true, true);

    public static TerminalCapabilities detect() {
        return detect(
                System.getenv(),
                System.getProperty("blbx.ansi"),
                System.getProperty("os.name", ""),
                Charset.defaultCharset()
        );
    }

    static TerminalCapabilities detect(
            Map<String, String> env,
            String ansiPropertyOverride,
            String osName,
            Charset defaultCharset
    ) {
        Objects.requireNonNull(env, "env must not be null");
        String safeOs = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        boolean isWindows = safeOs.contains("win");

        String term = env.getOrDefault("TERM", "");
        String colorTerm = env.getOrDefault("COLORTERM", "");
        String wtSession = env.get("WT_SESSION");
        String conEmuAnsi = env.getOrDefault("ConEmuANSI", "");
        String ansicon = env.get("ANSICON");
        String termProgram = env.getOrDefault("TERM_PROGRAM", "");
        boolean noColor = env.containsKey("NO_COLOR") && !env.get("NO_COLOR").isEmpty();

        boolean ansi;
        if (ansiPropertyOverride != null && !ansiPropertyOverride.isBlank()) {
            ansi = Boolean.parseBoolean(ansiPropertyOverride.trim());
        } else if (noColor || "dumb".equalsIgnoreCase(term)) {
            ansi = false;
        } else if (isWindows) {
            ansi = (wtSession != null && !wtSession.isBlank())
                    || (ansicon != null && !ansicon.isBlank())
                    || "ON".equalsIgnoreCase(conEmuAnsi)
                    || !termProgram.isBlank()
                    || term.toLowerCase(Locale.ROOT).contains("xterm")
                    || term.toLowerCase(Locale.ROOT).contains("ansi")
                    || term.toLowerCase(Locale.ROOT).contains("color");
        } else {
            ansi = !term.isBlank();
        }

        boolean trueColor = ansi && (
                "truecolor".equalsIgnoreCase(colorTerm)
                        || "24bit".equalsIgnoreCase(colorTerm)
                        || (wtSession != null && !wtSession.isBlank())
                        || "vscode".equalsIgnoreCase(termProgram)
                        || "iTerm.app".equalsIgnoreCase(termProgram)
        );

        String lang = env.getOrDefault("LANG", "") + env.getOrDefault("LC_ALL", "");
        boolean unicode = StandardCharsets.UTF_8.equals(defaultCharset)
                || (wtSession != null && !wtSession.isBlank())
                || lang.toLowerCase(Locale.ROOT).contains("utf-8")
                || lang.toLowerCase(Locale.ROOT).contains("utf8");

        return new TerminalCapabilities(ansi, trueColor, unicode);
    }

    public String color(BlbxPalette palette) {
        if (!ansiEnabled || palette == null) {
            return "";
        }
        return trueColorEnabled ? palette.ansiTrueColor() : palette.ansi16();
    }

    public String bold() {
        return ansiEnabled ? BlbxPalette.ANSI_BOLD : "";
    }

    public String reset() {
        return ansiEnabled ? BlbxPalette.ANSI_RESET : "";
    }
}
