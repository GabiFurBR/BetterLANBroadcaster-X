package com.betterlanbroadcasterx.modded;

import java.nio.file.Path;
import java.util.Objects;

/**
 * What the shared mod code needs to know about the running mod loader.
 *
 * @param displayName     loader name shown to administrators (for example {@code "Fabric"})
 * @param modrinthLoader  loader name used by Modrinth (for example {@code "fabric"})
 * @param configDirectory directory that holds {@code config.yml} and {@code lang/}
 * @param modVersion      installed BLBX version
 */
public record ModPlatform(String displayName, String modrinthLoader, Path configDirectory, String modVersion) {

    public ModPlatform {
        Objects.requireNonNull(displayName, "displayName must not be null");
        Objects.requireNonNull(modrinthLoader, "modrinthLoader must not be null");
        Objects.requireNonNull(configDirectory, "configDirectory must not be null");
        Objects.requireNonNull(modVersion, "modVersion must not be null");
    }
}
