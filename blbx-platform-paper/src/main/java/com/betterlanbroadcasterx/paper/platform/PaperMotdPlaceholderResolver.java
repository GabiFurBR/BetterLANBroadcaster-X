package com.betterlanbroadcasterx.paper.platform;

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
 * Paper-specific {@link PlaceholderResolver} that resolves core {@code {online}} / {@code {max}}
 * placeholders and formats Adventure MiniMessage tags and legacy {@code &} color codes into
 * legacy section codes ({@code §}) expected by Minecraft LAN clients.
 */
public final class PaperMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver = new CorePlaceholderResolver();
    private final BlbxLogger logger;

    public PaperMotdPlaceholderResolver(BlbxLogger logger) {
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
                logger.debug("MiniMessage parse fallback for MOTD: " + exception.getMessage());
            }
        }
        return LegacyColorFormatter.translateAmpersandCodes(withPlaceholders);
    }
}
