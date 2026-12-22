package com.betterlanbroadcasterx.core.placeholder;

import java.net.InetSocketAddress;

/**
 * Platform-supplied read-only status provider used by {@code blbx-core}.
 *
 * <p><strong>Thread-safety contract:</strong> Every method may be called from a background network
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

    /**
     * Returns whether players can also connect through the IPv6 addresses of this computer, which is what Forge and
     * NeoForge clients do with a server from the LAN list. A server bound to one address refuses them.
     */
    default boolean acceptsIpv6() {
        return true;
    }

    /**
     * @param serverIp {@code server-ip} of {@code server.properties}, empty when the server listens on every address
     */
    static boolean listensOnEveryAddress(String serverIp) {
        return serverIp == null || serverIp.isBlank() || serverIp.equals("0.0.0.0") || serverIp.equals("::");
    }

    static boolean listensOnEveryAddress(InetSocketAddress bound) {
        return bound != null && bound.getAddress() != null && bound.getAddress().isAnyLocalAddress();
    }
}
