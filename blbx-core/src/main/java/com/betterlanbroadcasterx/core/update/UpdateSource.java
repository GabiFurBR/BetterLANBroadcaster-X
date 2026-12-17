package com.betterlanbroadcasterx.core.update;

import java.io.IOException;
import java.util.List;

/**
 * Provides the stable releases available for the running platform.
 */
@FunctionalInterface
public interface UpdateSource {

    /**
     * Fetches the published releases. May block on network I/O.
     */
    List<PublishedVersion> fetch() throws IOException;

    /**
     * Returns a source without releases, so nothing is ever requested or reported.
     */
    static UpdateSource none() {
        return List::of;
    }

    /**
     * Creates the source once the platform is known.
     */
    @FunctionalInterface
    interface Factory {

        /**
         * @param loader           Modrinth loader name (for example {@code "velocity"})
         * @param minecraftVersion running Minecraft version, or {@code null} for proxies
         */
        UpdateSource create(String loader, String minecraftVersion);
    }
}
