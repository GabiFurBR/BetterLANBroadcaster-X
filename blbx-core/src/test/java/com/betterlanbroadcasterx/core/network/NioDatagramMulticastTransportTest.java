package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

        assertThrows(IOException.class, () -> transport.sendAll("[MOTD]Test[/MOTD][AD]25565[/AD]".getBytes(StandardCharsets.UTF_8)));

        assertDoesNotThrow(transport::close);
        assertDoesNotThrow(transport::close);
    }

    @Test
    @DisplayName("JvmNetworkInterfaceProvider enumerates host interfaces safely without throwing on normal hosts")
    void jvmProviderEnumeratesSafely() {
        JvmNetworkInterfaceProvider provider = new JvmNetworkInterfaceProvider();
        List<NetworkInterfaceDescriptor> listed = assertDoesNotThrow(provider::listInterfaces);
        assertTrue(listed != null);
    }
}
