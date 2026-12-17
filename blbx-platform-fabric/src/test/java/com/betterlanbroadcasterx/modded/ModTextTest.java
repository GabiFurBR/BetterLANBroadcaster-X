package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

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
    void onlyCommandsThatUseArgumentsAcceptThem() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ModCommands.register(dispatcher, () -> null);

        for (String root : BlbxCommandRouter.COMMAND_ROOTS) {
            CommandNode<CommandSourceStack> commands = dispatcher.getRoot().getChild(root);
            for (String name : List.of("setmotd", "setport", "setdelay", "setinterface", "debug", "interfaces", "menu")) {
                assertEquals(1, commands.getChild(name).getChildren().size(), name);
            }
            for (String name : List.of("doctor", "start", "stop", "status")) {
                assertEquals(0, commands.getChild(name).getChildren().size(), name);
            }
        }
    }

    @Test
    void splitsArguments() {
        assertArrayEquals(new String[0], ModCommands.split(""));
        assertArrayEquals(new String[]{"menu", "motd", "Hi"}, ModCommands.split("menu  motd Hi"));
    }
}
