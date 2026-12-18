package com.betterlanbroadcasterx.core.placeholder;

/**
 * Resolves dynamic placeholders within a MOTD template using a thread-safe {@link PlaceholderContext}.
 *
 * <p>Hooks into other plugins, such as PlaceholderAPI, live in the platform adapters and must always
 * remain outside {@code blbx-core}.</p>
 */
@FunctionalInterface
public interface PlaceholderResolver {

    /**
     * @return the resolved MOTD, or {@code null} when it is not known yet and nothing should be announced
     */
    String resolve(String template, PlaceholderContext context);

    /**
     * Whether the result can change while the template and the context stay the same, so it must not be cached.
     */
    default boolean isDynamic(String template) {
        return false;
    }
}
