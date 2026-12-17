package com.betterlanbroadcasterx.core.diagnostics;

import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Network checks needed by {@link LanDoctor}, separated so its decisions can be tested without a network.
 *
 * <p>Both methods block for up to the given time. Never call them from a server, region, or broadcast
 * thread: blocking the broadcast thread would silence the very announcements being listened for.</p>
 */
public interface LanProbe {

    /**
     * Listens on the Minecraft discovery address, as a client does, without sending anything.
     *
     * @param advertisedPort only announcements of this server port are reported
     * @throws IOException if no interface could be listened on
     */
    Capture listen(
            List<NetworkInterfaceDescriptor> interfaces,
            int advertisedPort,
            Duration duration
    ) throws IOException;

    /**
     * Tries to connect to every host at the same time.
     *
     * @return the hosts that accepted the connection
     */
    Set<String> reachableHosts(Collection<String> hosts, int port, Duration timeout) throws IOException;

    /**
     * @param interfaceNames interfaces that were actually listened on
     * @param senders        address and UDP port of each sender heard; one sender always uses the same port
     */
    record Capture(Set<String> interfaceNames, Set<InetSocketAddress> senders) {

        public Capture {
            interfaceNames = Set.copyOf(interfaceNames);
            senders = Set.copyOf(senders);
        }
    }
}
