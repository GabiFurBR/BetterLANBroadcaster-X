package com.betterlanbroadcasterx.core.config;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/**
 * Persistence contract for loading and storing {@link BroadcastConfig} snapshots.
 *
 * <p>Concrete YAML persistence is intentionally deferred until the YAML backend choice is confirmed.
 * Implementations targeting game servers (especially Paper and Folia) must ensure that runtime
 * mutations such as {@code /blb start} and {@code /blb stop} can persist via {@link #saveAsync}
 * without blocking server or region threads.</p>
 */
public interface ConfigStore {

    /**
     * Loads and validates the configuration from backing storage, creating defaults if absent.
     */
    BroadcastConfig load() throws IOException;

    /**
     * Reloads the configuration from backing storage.
     */
    BroadcastConfig reload() throws IOException;

    /**
     * Synchronously persists the validated configuration snapshot to backing storage.
     */
    void save(BroadcastConfig config) throws IOException;

    /**
     * Persists the validated configuration asynchronously without blocking the caller's thread.
     */
    CompletableFuture<Void> saveAsync(BroadcastConfig config);
}
