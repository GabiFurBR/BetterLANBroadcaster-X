package com.betterlanbroadcasterx.velocity.platform;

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
 * Velocity {@link PlaceholderResolver} resolving the core placeholders via
 * {@link CorePlaceholderResolver} and formatting MiniMessage tags and legacy {@code &} color codes
 * into legacy section codes ({@code §}) understood by Minecraft LAN discovery clients.
 */
public final class VelocityMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver;
    private final BlbxLogger logger;

    public VelocityMotdPlaceholderResolver(CorePlaceholderResolver coreResolver, BlbxLogger logger) {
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
                logger.debug("MiniMessage parse fallback for Velocity MOTD: " + exception.getMessage());
            }
        }
        return LegacyColorFormatter.translateAmpersandCodes(withPlaceholders);
    }
}
