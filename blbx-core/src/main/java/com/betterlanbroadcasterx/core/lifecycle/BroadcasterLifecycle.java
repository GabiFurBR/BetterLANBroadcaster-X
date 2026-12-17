package com.betterlanbroadcasterx.core.lifecycle;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;

import java.util.concurrent.CompletableFuture;

/**
 * Lifecycle management contract for the BetterLANBroadcasterX runtime.
 *
 * <p>Operations return {@link CompletableFuture} so platform adapters (particularly Paper and Folia)
 * can invoke start, stop, and reconfiguration without blocking server or region threads on network I/O.</p>
 */
public interface BroadcasterLifecycle {

    /**
     * Starts broadcasting once, failing the returned future when it cannot start.
     */
    CompletableFuture<Void> start(BroadcastConfig config);

    /**
     * Applies {@code config} to a broadcast that should be active. If the network is not ready yet, the
     * future still completes normally and the start is retried in the background until it succeeds or
     * {@link #stop()} / {@link #shutdown()} is called.
     */
    CompletableFuture<Void> startWithRetry(BroadcastConfig config);

    CompletableFuture<Void> reconfigure(BroadcastConfig config);

    CompletableFuture<Void> stop();

    CompletableFuture<Void> shutdown();

    BroadcasterState state();

    BroadcasterStatus status();
}
