package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LanWorldTextTest {

    private static final PlaceholderContext PLAYERS = new PlaceholderContext(2, 8);

    @Test
    void defaultTextIsTheOneMinecraftUses() {
        assertEquals("Steve - My World", text("Steve", "My World").resolve(LanWorldText.DEFAULT, PLAYERS));
    }

    @Test
    void formatsTheTextButNeverTheNames() {
        assertEquals(
                "§l&a{online} {player}§7 by &cSteve (2/8, 26.1.2, Fabric)",
                text("&cSteve", "&a{online} {player}")
                        .resolve("&l{world}&7 by {player} ({online}/{max}, {version}, {server})", PLAYERS)
        );
    }

    private static LanWorldText text(String player, String world) {
        return new LanWorldText(new CorePlaceholderResolver("26.1.2", "Fabric"), player, world);
    }
}
