package com.betterlanbroadcasterx.sponge.platform;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Objects;

/**
 * Sponge {@link PlaceholderResolver} resolving the core placeholders, Adventure
 * MiniMessage tags (natively provided by SpongeAPI 10+), and legacy {@code &} color codes.
 */
public final class SpongeMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver;
    private final BlbxLogger logger;

    public SpongeMotdPlaceholderResolver(CorePlaceholderResolver coreResolver, BlbxLogger logger) {
        this.coreResolver = Objects.requireNonNull(coreResolver, "coreResolver must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        String withPlaceholders = coreResolver.resolve(template, context);
        if (withPlaceholders.isEmpty()) {
            return "";
        }
        if (LegacyColorFormatter.containsMiniMessageTag(withPlaceholders)) {
            try {
                Component component = MiniMessage.miniMessage().deserialize(withPlaceholders);
                return LegacyComponentSerializer.legacySection().serialize(component);
            } catch (RuntimeException exception) {
                logger.debug("MiniMessage parse fallback for Sponge MOTD: " + exception.getMessage());
            }
        }
        return LegacyColorFormatter.translateAmpersandCodes(withPlaceholders);
    }
}
