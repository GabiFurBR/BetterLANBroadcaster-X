package com.betterlanbroadcasterx.modded;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Covers the code shared by Fabric and NeoForge that does not need a running server.
 */
class ModTextTest {

    @Test
    void makesOnlyTheUrlClickable() {
        Component message = ModText.withLink("Download: https://modrinth.com/plugin/blbx/version/AbC1 now");

        assertEquals("Download: https://modrinth.com/plugin/blbx/version/AbC1 now", message.getString());
        assertNull(message.getStyle().getClickEvent());
        assertEquals(
                new ClickEvent.OpenUrl(URI.create("https://modrinth.com/plugin/blbx/version/AbC1")),
                message.getSiblings().get(0).getStyle().getClickEvent()
        );
        assertNull(message.getSiblings().get(1).getStyle().getClickEvent());
    }

    @Test
    void keepsTextWithoutUrl() {
        assertEquals(Component.literal("plain"), ModText.withLink("plain"));
    }

    @Test
    void splitsArguments() {
        assertArrayEquals(new String[0], ModCommands.split(""));
        assertArrayEquals(new String[]{"menu", "motd", "Hi"}, ModCommands.split("menu  motd Hi"));
    }
}
