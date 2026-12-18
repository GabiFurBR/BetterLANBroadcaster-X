package com.betterlanbroadcasterx.bungee.platform;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;

import java.util.Objects;

/**
 * BungeeCord/Waterfall {@link PlaceholderResolver} resolving the core placeholders
 * and legacy {@code &} color codes via {@link LegacyColorFormatter}.
 */
public final class BungeeMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver;

    public BungeeMotdPlaceholderResolver(CorePlaceholderResolver coreResolver) {
        this.coreResolver = Objects.requireNonNull(coreResolver, "coreResolver must not be null");
    }

    /**
     * Shortens Waterfall's list of every supported version ({@code "1.8.x, 1.9.x, 26.x"}) to the
     * {@code "1.8.x-26.x"} form BungeeCord uses.
     */
    public static String versionRange(String versions) {
        if (versions == null || versions.indexOf(',') < 0) {
            return versions;
        }
        return versions.substring(0, versions.indexOf(',')).trim()
                + "-" + versions.substring(versions.lastIndexOf(',') + 1).trim();
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        String resolved = coreResolver.resolve(template, context);
        return LegacyColorFormatter.translateAmpersandCodes(resolved);
    }
}
