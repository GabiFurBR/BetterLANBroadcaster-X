package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;

import java.io.IOException;
import java.util.List;

/**
 * Transport SPI contract for the future IPv4 UDP multicast engine (planned with
 * {@link java.nio.channels.DatagramChannel} using {@link java.net.StandardProtocolFamily#INET}).
 *
 * <h2>Required Architectural Guarantees (Phase 2+)</h2>
 * <ul>
 *   <li><strong>Multi-interface support:</strong> one IPv4 channel per selected interface configured
 *       with {@code IP_MULTICAST_IF} and {@code IP_MULTICAST_TTL}, bound to wildcard ephemeral port.</li>
 *   <li><strong>No blocking network I/O under shared locks:</strong> channel sends, opens, and OS
 *       interface enumerations must never block administrative command or Minecraft server/region threads.</li>
 *   <li><strong>Atomic replacement:</strong> reconfiguration opens replacement channels before swapping
 *       and closing the previous set so a failed reconfiguration never breaks an active broadcast.</li>
 *   <li><strong>Throttled recovery:</strong> transient send errors trigger rate-limited interface refresh
 *       attempts without tight retry loops or log flooding.</li>
 *   <li><strong>Predictable cleanup:</strong> {@link #close()} deterministically releases every open
 *       channel and descriptor without silently swallowing errors.</li>
 * </ul>
 */
public interface MulticastTransport extends AutoCloseable {

    /**
     * Opens or replaces transport channels for the supplied configuration and selected interfaces.
     */
    void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) throws IOException;

    /**
     * Transmits an encoded UTF-8 discovery payload across all active interface channels.
     *
     * @param ipv6 whether interfaces with IPv6 also send it to {@link LanDiscoveryProtocol#IPV6_MULTICAST_ADDRESS}
     * @return immutable per-cycle delivery counters of the IPv4 group (sent vs failed)
     */
    SendResult sendAll(byte[] payload, boolean ipv6) throws IOException;

    /**
     * Returns an immutable snapshot of currently open interfaces managed by this transport.
     */
    List<NetworkInterfaceDescriptor> activeInterfaces();

    /**
     * Closes all open channels and releases underlying OS descriptors.
     */
    @Override
    void close() throws IOException;

    /**
     * Immutable outcome of a single multicast broadcast cycle across active interfaces.
     */
    record SendResult(int sentCount, int failedCount) {
        public SendResult {
            if (sentCount < 0 || failedCount < 0) {
                throw new IllegalArgumentException("SendResult counts must not be negative.");
            }
        }

        public boolean anySucceeded() {
            return sentCount > 0;
        }

        public boolean anyFailed() {
            return failedCount > 0;
        }
    }
}
