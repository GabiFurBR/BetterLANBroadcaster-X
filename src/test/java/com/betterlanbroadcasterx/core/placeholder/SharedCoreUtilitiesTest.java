package com.betterlanbroadcasterx.core.placeholder;

import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuAction;
import com.betterlanbroadcasterx.core.menu.MenuEntry;
import com.betterlanbroadcasterx.core.menu.MenuIcon;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SharedCoreUtilitiesTest {

    @Test
    void legacyColorFormatterTranslatesValidCodesAndDetectsMiniMessageTags() {
        assertEquals("§aHello §lWorld &z &", LegacyColorFormatter.translateAmpersandCodes("&AHello &LWorld &z &"));
        assertEquals("", LegacyColorFormatter.translateAmpersandCodes(null));
        assertTrue(LegacyColorFormatter.containsMiniMessageTag("<green>Hi</green>"));
        assertFalse(LegacyColorFormatter.containsMiniMessageTag("Plain text > <"));
    }

    @Test
    void textControlPanelSessionManagerTracksIndicesExpiresAndPurgesSessions() {
        Instant[] now = {Instant.parse("2026-01-01T12:00:00Z")};
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now[0];
            }
        };

        TextControlPanelSessionManager manager = new TextControlPanelSessionManager(
                clock,
                Duration.ofMinutes(5),
                Duration.ofSeconds(30)
        );

        UUID player = UUID.randomUUID();
        MenuView view = new MenuView(
                MenuSection.MAIN_DASHBOARD,
                54,
                0,
                1,
                "Dashboard",
                List.of(new MenuEntry(10, "item.1", MenuIcon.INFO, "Item", List.of(), MenuAction.none(), false, true)),
                null
        );

        var session = manager.openNewSession(player, new ControlPanelSession("Admin"), view, "blb");
        assertEquals(1, manager.activeCount());
        assertTrue(session.indexedEntries().containsKey(1));
        assertEquals(10, session.indexedEntries().get(1).slot());

        manager.markAwaitingTextInput(session);
        assertTrue(session.isAwaitingTextInput());
        now[0] = now[0].plusSeconds(35);
        assertTrue(manager.getActiveSession(player).isPresent());
        assertFalse(session.isAwaitingTextInput());

        now[0] = now[0].plus(Duration.ofMinutes(6));
        assertEquals(1, manager.purgeExpired());
        assertEquals(0, manager.activeCount());
    }
}
