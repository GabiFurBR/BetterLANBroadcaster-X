package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;

import java.util.List;
import java.util.Objects;

/**
 * Immutable atomic snapshot of runtime broadcaster state and delivery counters.
 *
 * <p>Designed to be published via an atomic reference so administrative commands such as
 * {@code /blb status} can inspect runtime telemetry without acquiring network I/O locks.</p>
 */
public record BroadcasterStatus(
        BroadcasterState state,
        int advertisedPort,
        List<NetworkInterfaceDescriptor> activeInterfaces,
        long cycles,
        long packetsSent,
        long packetsFailed,
        long lastSuccessEpochMillis,
        String lastError
) {

    public BroadcasterStatus {
        Objects.requireNonNull(state, "state must not be null");
        if (advertisedPort < 0 || advertisedPort > 65_535) {
            throw new IllegalArgumentException("advertisedPort must be in range 0..65535, got: " + advertisedPort);
        }
        activeInterfaces = activeInterfaces == null ? List.of() : List.copyOf(activeInterfaces);
        if (cycles < 0 || packetsSent < 0 || packetsFailed < 0 || lastSuccessEpochMillis < 0) {
            throw new IllegalArgumentException("Counters and timestamps must not be negative.");
        }
    }

    public static BroadcasterStatus initial() {
        return new BroadcasterStatus(BroadcasterState.STOPPED, 0, List.of(), 0L, 0L, 0L, 0L, null);
    }

    public boolean isRunning() {
        return state == BroadcasterState.RUNNING;
    }
}
