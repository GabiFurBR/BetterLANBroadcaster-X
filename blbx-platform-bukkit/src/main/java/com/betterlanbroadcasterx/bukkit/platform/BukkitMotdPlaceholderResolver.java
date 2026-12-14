package com.betterlanbroadcasterx.bukkit.platform;

import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Unified Bukkit-ecosystem {@link PlaceholderResolver}.
 *
 * <p>Resolves core {@code {online}} / {@code {max}} placeholders, translates optional Adventure
 * MiniMessage tags when running on Paper/Purpur/Folia via an isolated bridge, and translates legacy
 * {@code &} color codes into Minecraft LAN {@code §} codes on every Bukkit-compatible server.</p>
 */
public final class BukkitMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver = new CorePlaceholderResolver();
    private final UnaryOperator<String> miniMessageBridge;
    private final BlbxLogger logger;

    public BukkitMotdPlaceholderResolver() {
        this(null, BlbxLogger.noop());
    }

    public BukkitMotdPlaceholderResolver(UnaryOperator<String> miniMessageBridge, BlbxLogger logger) {
        this.miniMessageBridge = miniMessageBridge;
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        String withPlaceholders = coreResolver.resolve(template, context);
        if (withPlaceholders.isEmpty()) {
            return "";
        }

        if (miniMessageBridge != null && LegacyColorFormatter.containsMiniMessageTag(withPlaceholders)) {
            try {
                String converted = miniMessageBridge.apply(withPlaceholders);
                if (converted != null) {
                    return LegacyColorFormatter.translateAmpersandCodes(converted);
                }
            } catch (RuntimeException | LinkageError exception) {
                logger.debug("MiniMessage parse fallback for MOTD: " + exception.getMessage());
            }
        }
        return LegacyColorFormatter.translateAmpersandCodes(withPlaceholders);
    }
}
