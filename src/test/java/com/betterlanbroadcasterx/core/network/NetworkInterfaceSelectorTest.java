package com.betterlanbroadcasterx.core.network;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkInterfaceSelectorTest {

    private final NetworkInterfaceSelector selector = new NetworkInterfaceSelector();

    private static NetworkInterfaceDescriptor nic(
            String name,
            String displayName,
            List<String> ipv4s,
            boolean up,
            boolean loopback,
            boolean multicast,
            boolean virtual,
            boolean p2p
    ) {
        return new NetworkInterfaceDescriptor(name, displayName, ipv4s, up, loopback, multicast, virtual, p2p);
    }

    @Test
    @DisplayName("Auto mode selects all eligible interfaces, deduplicates names, and honors exclusions")
    void autoModeSelectsEligibleAndFiltersExclusions() {
        NetworkInterfaceDescriptor eth0 = nic("eth0", "Realtek PCIe GbE Family Controller", List.of("192.168.1.50"), true, false, true, false, false);
        NetworkInterfaceDescriptor eth0Dup = nic("ETH0", "Duplicate Entry", List.of("192.168.1.51"), true, false, true, false, false);
        NetworkInterfaceDescriptor vpn = nic("radmin0", "Radmin VPN", List.of("26.10.20.30"), true, false, true, true, true);
        NetworkInterfaceDescriptor docker = nic("docker0", "Docker Bridge", List.of("172.17.0.1"), true, false, true, true, false);
        NetworkInterfaceDescriptor loopback = nic("lo", "Loopback", List.of("127.0.0.1"), true, true, true, false, false);
        NetworkInterfaceDescriptor downNic = nic("wlan0", "Wi-Fi", List.of("192.168.1.99"), false, false, true, false, false);
        NetworkInterfaceDescriptor noMulticast = nic("tun0", "WireGuard", List.of("10.0.0.2"), true, false, false, true, true);

        List<NetworkInterfaceDescriptor> selected = selector.select(
                List.of(eth0, eth0Dup, vpn, docker, loopback, downNic, noMulticast),
                "auto",
                List.of("172.17.0.1")
        );

        assertEquals(List.of(eth0, vpn), selected);
    }

    @Test
    @DisplayName("Manual mode supports display names with spaces and secondary IPv4 addresses")
    void manualModeSupportsDisplayNamesWithSpacesAndSecondaryIpv4() {
        NetworkInterfaceDescriptor multiIp = nic(
                "eth1",
                "Intel(R) Ethernet Connection",
                List.of("169.254.12.34", "192.168.50.10"),
                true,
                false,
                true,
                false,
                false
        );

        assertEquals(Optional.of("192.168.50.10"), multiIp.primaryIpv4());
        assertEquals(List.of(multiIp), selector.select(List.of(multiIp), "Intel(R) Ethernet Connection", List.of()));
        assertEquals(List.of(multiIp), selector.select(List.of(multiIp), "192.168.50.10", List.of()));
        assertEquals(List.of(multiIp), selector.select(List.of(multiIp), "169.254.12.34", List.of()));
    }

    @Test
    @DisplayName("Manual mode rejects missing, excluded, or ineligible interfaces with explicit errors")
    void manualModeRejectsInvalidSelections() {
        NetworkInterfaceDescriptor eth0 = nic("eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false);
        NetworkInterfaceDescriptor down = nic("eth1", "Offline NIC", List.of("192.168.1.11"), false, false, true, false, false);

        assertThrows(NetworkInterfaceSelectionException.class,
                () -> selector.select(List.of(eth0), "missing0", List.of()));
        assertThrows(NetworkInterfaceSelectionException.class,
                () -> selector.select(List.of(eth0), "eth0", List.of("Ethernet")));
        assertThrows(NetworkInterfaceSelectionException.class,
                () -> selector.select(List.of(down), "eth1", List.of()));
    }

    @Test
    @DisplayName("Auto mode throws when all interfaces are filtered out")
    void autoModeThrowsWhenNothingRemains() {
        NetworkInterfaceDescriptor eth0 = nic("eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false);

        assertThrows(NetworkInterfaceSelectionException.class,
                () -> selector.select(List.of(eth0), "auto", List.of("eth0")));
        assertThrows(NetworkInterfaceSelectionException.class,
                () -> selector.select(List.of(), "auto", List.of()));
    }

    @Test
    @DisplayName("Descriptor filters out loopback IPv4 addresses and handles APIPA fallback")
    void descriptorFiltersLoopbackAndHandlesApipaFallback() {
        NetworkInterfaceDescriptor apipaOnly = nic("eth2", "APIPA", List.of("127.0.0.1", "169.254.1.5"), true, false, true, false, false);
        assertEquals(List.of("169.254.1.5"), apipaOnly.ipv4Addresses());
        assertEquals(Optional.of("169.254.1.5"), apipaOnly.primaryIpv4());
        assertTrue(apipaOnly.isMulticastEligible());
    }
}
