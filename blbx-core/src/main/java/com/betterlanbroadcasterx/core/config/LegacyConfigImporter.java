package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import dev.dejvokep.boostedyaml.YamlDocument;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Copies the settings of BetterLANBroadcaster 1.x, which was a separate plugin with its own folder.
 *
 * <p>Only runs while BLBX has no configuration yet, and never changes the old file.</p>
 */
public final class LegacyConfigImporter {

    private final BlbxLogger logger;

    public LegacyConfigImporter(BlbxLogger logger) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    /**
     * Creates the configuration of {@code store} from {@code legacyFile}, when the first does not exist and
     * the second does. A problem with the old file never prevents BLBX from starting with its defaults.
     */
    public void importInto(YamlConfigStore store, Path legacyFile) {
        if (Files.exists(store.configFile()) || Files.notExists(legacyFile)) {
            return;
        }
        try {
            BroadcastConfig imported = read(legacyFile);
            store.save(imported);
            logger.info("Imported your BetterLANBroadcaster 1.x settings from " + legacyFile + ".");
            if (!imported.broadcastEnabled()) {
                logger.info("LAN broadcasting is off, as it was in 1.x. Run /blb start to turn it on.");
            }
        } catch (IOException | RuntimeException exception) {
            logger.warn("Could not import the BetterLANBroadcaster 1.x settings from " + legacyFile
                    + ". Default settings will be used.", exception);
        }
    }

    private BroadcastConfig read(Path legacyFile) throws IOException {
        YamlDocument document;
        try (InputStream input = Files.newInputStream(legacyFile)) {
            document = YamlConfigStore.parseYamlStream(input, legacyFile.toString());
        }

        BroadcastConfig config = BroadcastConfig.defaults();
        config = copy(config, YamlConfigStore.KEY_DEBUG, builder -> builder.debug(
                YamlConfigStore.readBoolean(document, YamlConfigStore.KEY_DEBUG, false)));
        config = copy(config, YamlConfigStore.KEY_BROADCAST_ENABLED, builder -> builder.broadcastEnabled(
                YamlConfigStore.readBoolean(document, YamlConfigStore.KEY_BROADCAST_ENABLED, true)));
        config = copy(config, YamlConfigStore.KEY_BROADCAST_DELAY_MS, builder -> builder.broadcastIntervalMs(
                YamlConfigStore.readLong(
                        document, YamlConfigStore.KEY_BROADCAST_DELAY_MS, BroadcastConfig.defaults().broadcastIntervalMs())));
        config = copy(config, YamlConfigStore.KEY_BROADCAST_PORT, builder -> builder.serverPort(
                YamlConfigStore.readServerPort(document, YamlConfigStore.KEY_BROADCAST_PORT, 0)));
        config = copy(config, YamlConfigStore.KEY_NETWORK_INTERFACE, builder -> builder.networkInterface(
                YamlConfigStore.readString(
                        document, YamlConfigStore.KEY_NETWORK_INTERFACE, ConfigValidator.AUTO_VALUE)));
        config = copy(config, YamlConfigStore.KEY_NETWORK_INTERFACE_EXCLUDE, builder -> builder.networkInterfaceExcludes(
                YamlConfigStore.readStringList(
                        document, YamlConfigStore.KEY_NETWORK_INTERFACE_EXCLUDE, List.of())));
        config = copy(config, YamlConfigStore.KEY_MOTD, builder -> builder.motd(
                YamlConfigStore.readString(document, YamlConfigStore.KEY_MOTD, BroadcastConfig.DEFAULT_MOTD)));
        // 1.x had a few languages that BLBX does not, so those follow the operating system instead.
        config = copy(config, YamlConfigStore.KEY_LANGUAGE, builder -> builder.language(
                SupportedLocale.parse(YamlConfigStore.readString(
                                document, YamlConfigStore.KEY_LANGUAGE, BroadcastConfig.DEFAULT_LANGUAGE))
                        .map(SupportedLocale::code)
                        .orElse(SupportedLocale.AUTO_CODE)));
        return config;
    }

    private BroadcastConfig copy(BroadcastConfig config, String key, UnaryOperator<BroadcastConfig.Builder> setting) {
        try {
            return setting.apply(config.toBuilder()).build();
        } catch (ConfigValidationException exception) {
            logger.warn("Ignored the 1.x setting '" + key + "': " + exception.getMessage());
            return config;
        }
    }
}
