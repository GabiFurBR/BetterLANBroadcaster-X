package com.betterlanbroadcasterx.core.ui;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.menu.MenuAction;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuIcon;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisualIdentityAndBannerTest {

    @Test
    void paletteMatchesExtractedLogoBrandColorsAndStripsLegacyFormatting() {
        assertEquals("#84CDD5", BlbxPalette.BRAND_PRIMARY.hex());
        assertEquals("#1D2B43", BlbxPalette.BRAND_DEEP.hex());
        assertEquals("[BLBX] ", BlbxPalette.stripLegacyFormatting(BlbxPalette.brandBadge()));
        assertEquals("Hello World", BlbxPalette.stripLegacyFormatting("§bHello §aWorld§r"));
    }

    @Test
    void terminalCapabilitiesRespectsNoColorOverrideAndWindowsTerminal() {
        TerminalCapabilities noColor = TerminalCapabilities.detect(
                Map.of("NO_COLOR", "1", "TERM", "xterm-256color"),
                null,
                "Linux",
                StandardCharsets.UTF_8
        );
        assertFalse(noColor.ansiEnabled());
        assertTrue(noColor.unicodeBoxEnabled());

        TerminalCapabilities wt = TerminalCapabilities.detect(
                Map.of("WT_SESSION", "abc-123"),
                null,
                "Windows 11",
                StandardCharsets.UTF_8
        );
        assertTrue(wt.ansiEnabled());
        assertTrue(wt.trueColorEnabled());
        assertTrue(wt.unicodeBoxEnabled());

        TerminalCapabilities forcedOff = TerminalCapabilities.detect(
                Map.of("WT_SESSION", "abc-123"),
                "false",
                "Windows 11",
                StandardCharsets.ISO_8859_1
        );
        assertFalse(forcedOff.ansiEnabled());
    }

    @Test
    void startupBannerIsAlwaysEnglishAlignedAndSafeInPlainAndAnsiModes() {
        TerminalBannerRenderer.StartupBannerInfo info = TerminalBannerRenderer.StartupBannerInfo.of(
                "0.1.0-SNAPSHOT",
                "Paper",
                "1.21.11",
                SupportedLocale.JA_JP,
                false,
                false,
                25565,
                null
        );

        // Plain Unicode mode: exact fixed width 64 on every line, zero ANSI escapes, always English
        List<String> plainUnicode = new TerminalBannerRenderer(TerminalCapabilities.PLAIN_UNICODE).renderStartup(info);
        assertFalse(plainUnicode.isEmpty());
        for (String line : plainUnicode) {
            assertEquals(TerminalBannerRenderer.INNER_WIDTH + 2, line.length(), "Misaligned row: " + line);
            assertFalse(line.contains("\u001B"), "Unexpected ANSI code in plain mode");
        }
        String joined = String.join("\n", plainUnicode);
        assertTrue(joined.contains(BlbxIdentity.NAME));
        assertTrue(joined.contains("ONE BROADCASTER. EVERY PLATFORM."));
        assertTrue(joined.contains("Japanese (Japan) [ja-JP]"));
        assertTrue(joined.contains("Initialization complete"));
        assertFalse(joined.contains("日本語"));

        // Plain ASCII mode: no Unicode box chars, exact fixed width 64
        List<String> plainAscii = new TerminalBannerRenderer(TerminalCapabilities.PLAIN_ASCII).renderStartup(info);
        assertTrue(plainAscii.get(0).startsWith("+---"));
        for (String line : plainAscii) {
            assertEquals(TerminalBannerRenderer.INNER_WIDTH + 2, line.length(), "Misaligned ASCII row: " + line);
        }

        // ANSI TrueColor mode includes 24-bit color sequence for Signal Cyan #84CDD5
        List<String> ansi = new TerminalBannerRenderer(TerminalCapabilities.TRUECOLOR_UNICODE).renderStartup(info);
        assertTrue(ansi.stream().anyMatch(l -> l.contains(BlbxPalette.BRAND_PRIMARY.ansiTrueColor())));

        // Failure & shutdown banners
        List<String> failure = new TerminalBannerRenderer(TerminalCapabilities.PLAIN_UNICODE)
                .renderStartupFailure("0.1.0-SNAPSHOT", "Velocity", "Malformed config.yml");
        assertTrue(String.join("\n", failure).contains("Initialization failed"));
        assertTrue(String.join("\n", failure).contains("Rolled back cleanly"));

        List<String> shutdown = new TerminalBannerRenderer(TerminalCapabilities.PLAIN_UNICODE)
                .renderShutdown("0.1.0-SNAPSHOT", "Velocity");
        assertTrue(String.join("\n", shutdown).contains("Broadcaster stopped and resources released"));
    }

    @Test
    void controlPanelStyleAssignsSemanticColorsAndFormatsLoreLines() {
        MenuEntry running = new MenuEntry(10, "toggle", MenuIcon.STATUS_RUNNING, "Stop", List.of(), MenuAction.toggleBroadcast(), true, true);
        MenuEntry confirm = new MenuEntry(48, "confirm", MenuIcon.CONFIRM, "Confirm", List.of(), MenuAction.confirmPending(), true, true);
        MenuEntry cancel = new MenuEntry(50, "cancel", MenuIcon.CANCEL, "Cancel", List.of(), MenuAction.cancelPending(), false, true);
        MenuEntry disabled = new MenuEntry(22, "empty", MenuIcon.WARNING, "None", List.of(), MenuAction.none(), false, false);

        assertEquals(BlbxPalette.STATUS_SUCCESS, ControlPanelStyle.resolveTitleColor(running));
        assertEquals(BlbxPalette.STATUS_WARNING, ControlPanelStyle.resolveTitleColor(confirm));
        assertEquals(BlbxPalette.STATUS_ERROR, ControlPanelStyle.resolveTitleColor(cancel));
        assertEquals(BlbxPalette.TEXT_MUTED, ControlPanelStyle.resolveTitleColor(disabled));

        String formatted = ControlPanelStyle.formatLoreLineLegacy("Port: 25565");
        assertTrue(formatted.contains("§7Port:") && formatted.contains("§f 25565"));
    }
}
