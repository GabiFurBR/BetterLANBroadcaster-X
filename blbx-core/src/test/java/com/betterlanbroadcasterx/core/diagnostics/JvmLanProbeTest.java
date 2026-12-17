package com.betterlanbroadcasterx.core.diagnostics;

import com.betterlanbroadcasterx.core.network.JvmNetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.protocol.LanBroadcastPacket;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Uses real sockets, because a fake network cannot show that the probe hears anything.
 */
class JvmLanProbeTest {

    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final JvmLanProbe probe = new JvmLanProbe(BlbxLogger.noop(), cancelled::get);

    @Test
    @DisplayName("Hears the announcements of this computer on every interface and ignores other ports")
    void hearsOwnAnnouncements() throws Exception {
        List<NetworkInterfaceDescriptor> interfaces = eligibleInterfaces();
        assumeFalse(interfaces.isEmpty(), "This computer has no network");

        CompletableFuture<LanProbe.Capture> listening = CompletableFuture.supplyAsync(() -> {
            try {
                return probe.listen(interfaces, 61_234, Duration.ofSeconds(2));
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        });
        while (!listening.isDone()) {
            for (NetworkInterfaceDescriptor nic : interfaces) {
                announce(nic, 61_234);
                announce(nic, 61_235);
            }
            Thread.sleep(100);
        }

        LanProbe.Capture capture = listening.join();
        for (NetworkInterfaceDescriptor nic : interfaces) {
            if (capture.interfaceNames().contains(nic.name())) {
                assertTrue(capture.senders().stream().anyMatch(
                        sender -> nic.ipv4Addresses().contains(sender.getAddress().getHostAddress())
                ), () -> "Nothing was heard from " + nic.displayName());
            }
        }
        assertEquals(Set.of(), probe.listen(interfaces, 61_236, Duration.ofMillis(300)).senders());
    }

    @Test
    @DisplayName("Tells open ports from closed ones within the time limit")
    void testsPorts() throws IOException {
        int port;
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            port = server.getLocalPort();
            assertEquals(
                    Set.of("127.0.0.1"),
                    probe.reachableHosts(List.of("127.0.0.1"), port, Duration.ofSeconds(5))
            );
        }

        long start = System.nanoTime();
        assertEquals(Set.of(), probe.reachableHosts(List.of("127.0.0.1"), port, Duration.ofMillis(500)));
        assertTrue(elapsedSince(start).compareTo(Duration.ofSeconds(3)) < 0);
    }

    @Test
    @DisplayName("Stops waiting as soon as the plugin shuts down")
    void stopsWhenCancelled() throws IOException {
        List<NetworkInterfaceDescriptor> interfaces = eligibleInterfaces();
        assumeFalse(interfaces.isEmpty(), "This computer has no network");
        cancelled.set(true);

        long start = System.nanoTime();
        probe.listen(interfaces, 61_234, Duration.ofSeconds(30));
        assertTrue(elapsedSince(start).compareTo(Duration.ofSeconds(5)) < 0);
    }

    private static Duration elapsedSince(long start) {
        return Duration.ofNanos(System.nanoTime() - start);
    }

    private static List<NetworkInterfaceDescriptor> eligibleInterfaces() throws IOException {
        return new JvmNetworkInterfaceProvider().listInterfaces().stream()
                .filter(NetworkInterfaceDescriptor::isMulticastEligible)
                .toList();
    }

    private static void announce(NetworkInterfaceDescriptor nic, int port) throws IOException {
        try (DatagramChannel channel = DatagramChannel.open(StandardProtocolFamily.INET)) {
            // A TTL of zero keeps the test announcements inside this computer.
            channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 0);
            channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, NetworkInterface.getByName(nic.name()));
            channel.send(
                    ByteBuffer.wrap(new LanPacketCodec().encode(new LanBroadcastPacket("BLBX test", port))),
                    new InetSocketAddress(
                            InetAddress.getByName(LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS),
                            LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT
                    )
            );
        }
    }
}
