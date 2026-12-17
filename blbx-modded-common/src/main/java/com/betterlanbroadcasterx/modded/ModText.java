package com.betterlanbroadcasterx.modded;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds chat components from {@code §}-formatted text, which Minecraft clients render natively.
 */
final class ModText {

    private static final Pattern URL = Pattern.compile("https://[\\w./-]+");

    private ModText() {
    }

    /**
     * Converts text to a component, making the first {@code https} link clickable.
     */
    static Component withLink(String text) {
        Matcher link = URL.matcher(text);
        if (!link.find()) {
            return Component.literal(text);
        }
        URI uri = URI.create(link.group());
        return Component.literal(text.substring(0, link.start()))
                .append(Component.literal(link.group())
                        .withStyle(style -> style.withClickEvent(new ClickEvent.OpenUrl(uri)).withUnderlined(true)))
                .append(Component.literal(text.substring(link.end())));
    }

    static MutableComponent runCommand(String text, String command) {
        return Component.literal(text).withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
    }

    static MutableComponent suggestCommand(String text, String command) {
        return Component.literal(text).withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand(command)));
    }
}
