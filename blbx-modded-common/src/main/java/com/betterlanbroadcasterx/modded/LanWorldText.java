package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the text that a world opened to LAN shows in the Multiplayer screen.
 *
 * <p>The names are inserted exactly as they are, so a world called {@code &a {online}} keeps that name.</p>
 */
final class LanWorldText implements PlaceholderResolver {

    /**
     * The same text Minecraft announces.
     */
    static final String DEFAULT = "{player} - {world}";

    private static final Pattern NAMES = Pattern.compile("\\{player}|\\{world}");

    private final PlaceholderResolver placeholders;
    private final String player;
    private final String world;

    /**
     * @param placeholders resolves every placeholder except the names
     */
    LanWorldText(PlaceholderResolver placeholders, String player, String world) {
        this.placeholders = Objects.requireNonNull(placeholders, "placeholders must not be null");
        this.player = Objects.requireNonNull(player, "player must not be null");
        this.world = Objects.requireNonNull(world, "world must not be null");
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        StringBuilder result = new StringBuilder();
        Matcher names = NAMES.matcher(template);
        int start = 0;
        while (names.find()) {
            result.append(format(template.substring(start, names.start()), context));
            result.append(names.group().equals("{player}") ? player : world);
            start = names.end();
        }
        return result.append(format(template.substring(start), context)).toString();
    }

    private String format(String text, PlaceholderContext context) {
        return LegacyColorFormatter.translateAmpersandCodes(placeholders.resolve(text, context));
    }
}
