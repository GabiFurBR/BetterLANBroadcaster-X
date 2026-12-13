package com.betterlanbroadcasterx.core.placeholder;

/**
 * Resolves dynamic placeholders within a MOTD template using a thread-safe {@link PlaceholderContext}.
 *
 * <p>Phase 1 defines core {@code {online}} and {@code {max}} placeholders only. External placeholder
 * hooks (such as optional PlaceholderAPI support on compatible server platforms) are intentionally
 * deferred to later phases and must always remain outside {@code blbx-core}.</p>
 */
@FunctionalInterface
public interface PlaceholderResolver {

    String resolve(String template, PlaceholderContext context);
}
