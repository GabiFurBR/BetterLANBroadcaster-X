package com.betterlanbroadcasterx.core.platform;

import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;

import java.nio.file.Path;

/**
 * Top-level SPI contract implemented by each future platform adapter (Velocity, Paper, Spigot,
 * Folia, BungeeCord) to interact with {@code blbx-core}.
 */
public interface BlbxPlatform {

    /**
     * Human-readable platform identifier (for example {@code "Velocity"}, {@code "Paper"}, {@code "Folia"}).
     */
    String platformName();

    /**
     * Plugin data directory on disk for configuration and optional language overrides.
     */
    Path dataDirectory();

    BlbxLogger logger();

    ServerStatusProvider serverStatusProvider();

    BlbxScheduler scheduler();

    ConfigStore configStore();
}
