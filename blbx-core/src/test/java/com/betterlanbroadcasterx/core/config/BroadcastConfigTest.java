package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BroadcastConfigTest {

    @Test
    @DisplayName("Default configuration uses protocol-compatible safe defaults")
    void defaultsAreValidAndProtocolCompatible() {
        BroadcastConfig defaults = BroadcastConfig.defaults();

        assertTrue(defaults.broadcastEnabled());
        assertEquals(LanDiscoveryProtocol.DEFAULT_INTERVAL_MS, defaults.broadcastIntervalMs());
        assertEquals(0, defaults.serverPort());
        assertTrue(defaults.isAutoPort());
        assertEquals(LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS, defaults.multicastAddress());
        assertEquals(LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT, defaults.multicastPort());
        assertEquals(LanDiscoveryProtocol.DEFAULT_TTL, defaults.ttl());
        assertEquals("auto", defaults.networkInterface());
        assertTrue(defaults.isAutoInterface());
        assertTrue(defaults.networkInterfaceExcludes().isEmpty());
        assertEquals("A Minecraft Server", defaults.motd());
        assertFalse(defaults.debug());
        assertEquals("auto", defaults.language());
        assertTrue(defaults.metricsEnabled());
    }

    @Test
    @DisplayName("Normalizes, deduplicates, and protects immutability of excludes and fields")
    void normalizesAndPreservesImmutability() {
        List<String> mutableExcludes = new ArrayList<>();
        mutableExcludes.add("  docker0 ");
        mutableExcludes.add("DOCKER0");
        mutableExcludes.add("   ");
        mutableExcludes.add("Radmin VPN");

        BroadcastConfig config = BroadcastConfig.builder()
                .broadcastEnabled(true)
                .broadcastIntervalMs(2000L)
                .serverPort(25565)
                .networkInterface("  eth0  ")
                .networkInterfaceExcludes(mutableExcludes)
                .motd("My Server [{online}/{max}]")
                .language("  PT-BR ")
                .debug(true)
                .metricsEnabled(false)
                .build();

        mutableExcludes.add("mutated");

        assertTrue(config.broadcastEnabled());
        assertFalse(config.isAutoPort());
        assertFalse(config.isAutoInterface());
        assertEquals("eth0", config.networkInterface());
        assertEquals(List.of("docker0", "Radmin VPN"), config.networkInterfaceExcludes());
        assertEquals("pt-br", config.language());
        assertFalse(config.metricsEnabled());
        assertThrows(UnsupportedOperationException.class, () -> config.networkInterfaceExcludes().add("x"));
    }

    @Test
    @DisplayName("Parses server port supporting both 'auto' and numeric ports 0..65535")
    void parsesServerPortStrings() {
        assertEquals(0, ConfigValidator.parseServerPort("auto"));
        assertEquals(0, ConfigValidator.parseServerPort("  AUTO "));
        assertEquals(0, ConfigValidator.parseServerPort("0"));
        assertEquals(25565, ConfigValidator.parseServerPort("25565"));
        assertEquals(65535, ConfigValidator.parseServerPort("65535"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "-1", "65536", "abc", "25565.5"})
    @DisplayName("Rejects invalid server port strings")
    void rejectsInvalidServerPortStrings(String rawPort) {
        assertThrows(ConfigValidationException.class, () -> ConfigValidator.parseServerPort(rawPort));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L, 49L, 86_400_001L})
    @DisplayName("Rejects out-of-range broadcast intervals")
    void rejectsInvalidIntervals(long invalidInterval) {
        assertThrows(ConfigValidationException.class,
                () -> BroadcastConfig.builder().broadcastIntervalMs(invalidInterval).build());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 65_536})
    @DisplayName("Rejects out-of-range server ports")
    void rejectsInvalidServerPorts(int invalidPort) {
        assertThrows(ConfigValidationException.class,
                () -> BroadcastConfig.builder().serverPort(invalidPort).build());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 65_536})
    @DisplayName("Rejects invalid multicast ports")
    void rejectsInvalidMulticastPorts(int invalidPort) {
        assertThrows(ConfigValidationException.class,
                () -> BroadcastConfig.builder().multicastPort(invalidPort).build());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 256})
    @DisplayName("Rejects invalid TTL values")
    void rejectsInvalidTtl(int invalidTtl) {
        assertThrows(ConfigValidationException.class,
                () -> BroadcastConfig.builder().ttl(invalidTtl).build());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "localhost",
            "127.0.0.1",
            "192.168.1.1",
            "223.255.255.255",
            "240.0.0.1",
            "224.0.2.256",
            "224.00.2.60",
            "224.0.2",
            "ff02::1"
    })
    @DisplayName("Rejects non-multicast, non-IPv4, or malformed multicast addresses without DNS lookup")
    void rejectsInvalidMulticastAddresses(String invalidAddress) {
        assertThrows(ConfigValidationException.class,
                () -> BroadcastConfig.builder().multicastAddress(invalidAddress).build());
    }

    @Test
    @DisplayName("Accepts valid IPv4 multicast addresses across 224.0.0.0/4")
    void acceptsValidMulticastAddresses() {
        assertEquals("224.0.2.60", ConfigValidator.validateMulticastAddress(" 224.0.2.60 "));
        assertEquals("239.255.255.250", ConfigValidator.validateMulticastAddress("239.255.255.250"));
    }

    @Test
    @DisplayName("Rejects blank MOTD, blank network interface, and invalid language codes")
    void rejectsBlankTextAndBadLanguageCodes() {
        assertThrows(ConfigValidationException.class, () -> BroadcastConfig.builder().motd("   ").build());
        assertThrows(ConfigValidationException.class, () -> BroadcastConfig.builder().networkInterface("  ").build());
        assertThrows(ConfigValidationException.class, () -> BroadcastConfig.builder().language(" ").build());
        assertThrows(ConfigValidationException.class, () -> BroadcastConfig.builder().language("../en").build());
    }
}
