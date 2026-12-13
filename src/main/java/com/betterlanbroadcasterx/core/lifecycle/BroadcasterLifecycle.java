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

    CompletableFuture<Void> start(BroadcastConfig config);

    CompletableFuture<Void> reconfigure(BroadcastConfig config);

    CompletableFuture<Void> stop();

    CompletableFuture<Void> shutdown();

    BroadcasterState state();

    BroadcasterStatus status();
}
