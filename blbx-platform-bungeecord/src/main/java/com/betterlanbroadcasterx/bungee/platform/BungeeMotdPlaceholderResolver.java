package com.betterlanbroadcasterx.bungee.platform;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;

/**
 * BungeeCord/Waterfall {@link PlaceholderResolver} resolving {@code {online}} / {@code {max}}
 * and legacy {@code &} color codes via {@link LegacyColorFormatter}.
 */
public final class BungeeMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver = new CorePlaceholderResolver();

    @Override
    public String resolve(String template, PlaceholderContext context) {
        String resolved = coreResolver.resolve(template, context);
        return LegacyColorFormatter.translateAmpersandCodes(resolved);
    }
}
