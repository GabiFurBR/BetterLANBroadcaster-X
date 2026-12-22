package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class NioDatagramMulticastTransportTest {

    @Test
    @DisplayName("Rejects opening with empty or nonexistent interfaces and closes cleanly without leaking resources")
    void handlesInvalidOpenAndCleanCloseWithoutHostNicDependency() {
        NioDatagramMulticastTransport transport = new NioDatagramMulticastTransport();

        assertThrows(IOException.class, () -> transport.open(BroadcastConfig.defaults(), List.of()));
        assertTrue(transport.activeInterfaces().isEmpty());

        NetworkInterfaceDescriptor missingNic = new NetworkInterfaceDescriptor(
                "blbx-nonexistent-nic-9999",
                "Nonexistent Test Adapter",
                List.of("192.0.2.10"),
                true,
                false,
                true,
                false,
                false
        );

        assertThrows(IOException.class, () -> transport.open(BroadcastConfig.defaults(), List.of(missingNic)));
        assertTrue(transport.activeInterfaces().isEmpty());

        assertThrows(IOException.class, () -> transport.sendAll("[MOTD]Test[/MOTD][AD]25565[/AD]".getBytes(StandardCharsets.UTF_8), true));

        assertDoesNotThrow(transport::close);
        assertDoesNotThrow(transport::close);
    }

    @Test
    @DisplayName("Opens IPv4 channels even when the JVM prefers IPv6 addresses")
    void opensRealInterfacesWhenJvmPrefersIpv6() throws IOException {
        assertEquals("system", System.getProperty("java.net.preferIPv6Addresses"));
        List<NetworkInterfaceDescriptor> eligible = eligibleInterfaces();

        NioDatagramMulticastTransport transport = new NioDatagramMulticastTransport();
        try {
            transport.open(BroadcastConfig.defaults(), eligible);
            assertEquals(eligible, transport.activeInterfaces());
        } finally {
            transport.close();
        }
    }

    @Test
    @DisplayName("Also announces where Forge and NeoForge listen if the server accepts IPv6, even with IPv4-only interfaces")
    void announcesToIpv6Group() throws IOException {
        List<NetworkInterfaceDescriptor> eligible = eligibleInterfaces();
        Inet6Address group = (Inet6Address) InetAddress.getByName("ff75:230::60");
        byte[] payload = "[MOTD]Test[/MOTD][AD]25565[/AD]".getBytes(StandardCharsets.UTF_8);

        try (MulticastSocket receiver = new MulticastSocket(new InetSocketAddress("::", 0))) {
            assumeTrue(joinIpv6(receiver, group, eligible), "This host has no IPv6 multicast interface.");
            receiver.setSoTimeout(3_000);
            BroadcastConfig config = BroadcastConfig.builder().multicastPort(receiver.getLocalPort()).build();
            NioDatagramMulticastTransport transport = new NioDatagramMulticastTransport();
            try {
                transport.open(config, eligible);
                transport.sendAll("The server refuses IPv6".getBytes(StandardCharsets.UTF_8), false);
                assertEquals(new MulticastTransport.SendResult(eligible.size(), 0), transport.sendAll(payload, true));

                DatagramPacket packet = new DatagramPacket(new byte[1024], 1024);
                do {
                    receiver.receive(packet);
                } while (!(packet.getAddress() instanceof Inet6Address));
                assertArrayEquals(payload, Arrays.copyOf(packet.getData(), packet.getLength()));
            } finally {
                transport.close();
            }
            assertThrows(IOException.class, () -> transport.sendAll(payload, true));
        }
    }

    @Test
    @DisplayName("Logs a persistent interface failure once instead of on every attempt")
    void logsRepeatedInterfaceFailureOnce() {
        WarningCounter logger = new WarningCounter();
        NioDatagramMulticastTransport transport = new NioDatagramMulticastTransport(logger);
        NetworkInterfaceDescriptor missingNic = new NetworkInterfaceDescriptor(
                "blbx-nonexistent-nic-9999", null, List.of("192.0.2.10"), true, false, true, false, false
        );

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThrows(IOException.class, () -> transport.open(BroadcastConfig.defaults(), List.of(missingNic)));
        }

        assertEquals(1, logger.warnings);
    }

    @Test
    @DisplayName("JvmNetworkInterfaceProvider enumerates host interfaces safely without throwing on normal hosts")
    void jvmProviderEnumeratesSafely() {
        JvmNetworkInterfaceProvider provider = new JvmNetworkInterfaceProvider();
        List<NetworkInterfaceDescriptor> listed = assertDoesNotThrow(provider::listInterfaces);
        assertTrue(listed != null);
    }

    private static List<NetworkInterfaceDescriptor> eligibleInterfaces() throws IOException {
        List<NetworkInterfaceDescriptor> eligible = new JvmNetworkInterfaceProvider().listInterfaces().stream()
                .filter(NetworkInterfaceDescriptor::isMulticastEligible)
                .toList();
        assumeFalse(eligible.isEmpty(), "This host has no IPv4 multicast interface.");
        return eligible;
    }

    private static boolean joinIpv6(
            MulticastSocket receiver,
            Inet6Address group,
            List<NetworkInterfaceDescriptor> interfaces
    ) {
        boolean joined = false;
        for (NetworkInterfaceDescriptor descriptor : interfaces) {
            try {
                receiver.joinGroup(new InetSocketAddress(group, 0), NetworkInterface.getByName(descriptor.name()));
                joined = true;
            } catch (IOException ignored) {
                // This interface only has IPv4.
            }
        }
        return joined;
    }

    private static final class WarningCounter implements BlbxLogger {
        private int warnings;

        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
            warnings++;
        }

        @Override
        public void warn(String message, Throwable cause) {
            warnings++;
        }

        @Override
        public void error(String message) {
        }

        @Override
        public void error(String message, Throwable cause) {
        }

        @Override
        public void debug(String message) {
        }
    }
}
