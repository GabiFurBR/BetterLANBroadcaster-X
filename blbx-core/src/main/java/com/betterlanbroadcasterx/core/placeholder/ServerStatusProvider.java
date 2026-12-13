package com.betterlanbroadcasterx.core.placeholder;

/**
 * Platform-supplied read-only status provider used by {@code blbx-core}.
 *
 * <p><strong>Thread-safety contract:</strong> Both methods may be called from a background network
 * broadcasting thread. Platform adapters (especially Paper, Spigot, and Folia) must guarantee
 * lock-free or thread-safe reads (for example via atomic counters or pre-published snapshots) and
 * must never touch region-owned entities or unsafe server internals from this callback.</p>
 */
public interface ServerStatusProvider {

    /**
     * Returns an immutable snapshot of current online and maximum player counts.
     */
    PlaceholderContext placeholderContext();

    /**
     * Returns the server's detected listening TCP port in range {@code 1..65535}.
     */
    int detectedServerPort();
}
