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
 * <p>Resolves PlaceholderAPI placeholders when that plugin is installed, then the core ones, translates optional Adventure
 * MiniMessage tags when running on Paper/Purpur/Folia via an isolated bridge, and translates legacy
 * {@code &} color codes into Minecraft LAN {@code §} codes on every Bukkit-compatible server.</p>
 */
public final class BukkitMotdPlaceholderResolver implements PlaceholderResolver {

    private final CorePlaceholderResolver coreResolver;
    private final PlaceholderApiMotd placeholderApiMotd;
    private final UnaryOperator<String> miniMessageBridge;
    private final BlbxLogger logger;

    public BukkitMotdPlaceholderResolver() {
        this(new CorePlaceholderResolver(), null, null, BlbxLogger.noop());
    }

    /**
     * @param placeholderApiMotd {@code null} when PlaceholderAPI is not installed
     * @param miniMessageBridge  {@code null} when the server has no MiniMessage
     */
    public BukkitMotdPlaceholderResolver(
            CorePlaceholderResolver coreResolver,
            PlaceholderApiMotd placeholderApiMotd,
            UnaryOperator<String> miniMessageBridge,
            BlbxLogger logger
    ) {
        this.coreResolver = Objects.requireNonNull(coreResolver, "coreResolver must not be null");
        this.placeholderApiMotd = placeholderApiMotd;
        this.miniMessageBridge = miniMessageBridge;
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public boolean isDynamic(String template) {
        return placeholderApiMotd != null && PlaceholderApiMotd.mayContainPlaceholder(template);
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        String source = isDynamic(template) ? placeholderApiMotd.resolve(template) : template;
        if (source == null) {
            return null;
        }
        String withPlaceholders = coreResolver.resolve(source, context);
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
