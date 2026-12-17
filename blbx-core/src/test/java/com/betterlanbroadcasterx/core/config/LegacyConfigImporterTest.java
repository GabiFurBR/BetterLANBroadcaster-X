package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyConfigImporterTest {

    @TempDir
    Path plugins;

    private Path legacyFile;
    private YamlConfigStore store;

    @BeforeEach
    void setUp() throws IOException {
        legacyFile = Files.createDirectories(plugins.resolve("betterlanbroadcaster")).resolve("config.yml");
        store = new YamlConfigStore(plugins.resolve("betterlanbroadcasterx").resolve("config.yml"), Runnable::run);
    }

    @Test
    @DisplayName("Copies every 1.x setting and leaves the old file alone")
    void copiesSettings() throws IOException {
        String legacy = """
                language: br
                debug: true
                broadcast-enabled: false
                broadcast-delay-ms: 2000
                broadcast-port: 25570
                network-interface: "192.168.0.10"
                network-interface-exclude: ["Radmin VPN"]
                motd: "&aMy Server {online}/{max}"
                """;
        Files.writeString(legacyFile, legacy);

        BroadcastConfig config = importConfig();

        assertEquals("pt-br", config.language());
        assertTrue(config.debug());
        assertFalse(config.broadcastEnabled());
        assertEquals(2000L, config.broadcastIntervalMs());
        assertEquals(25570, config.serverPort());
        assertEquals("192.168.0.10", config.networkInterface());
        assertEquals(List.of("Radmin VPN"), config.networkInterfaceExcludes());
        assertEquals("&aMy Server {online}/{max}", config.motd());
        assertEquals(legacy, Files.readString(legacyFile));
    }

    @Test
    @DisplayName("Invalid or unsupported values use the default without losing the others")
    void skipsInvalidValues() throws IOException {
        Files.writeString(legacyFile, """
                language: sv
                broadcast-delay-ms: 5
                broadcast-port: "abc"
                motd: "Kept"
                """);

        BroadcastConfig config = importConfig();

        assertEquals("auto", config.language());
        assertEquals(1500L, config.broadcastIntervalMs());
        assertEquals(0, config.serverPort());
        assertEquals("Kept", config.motd());
    }

    @Test
    @DisplayName("Never replaces existing BLBX settings")
    void keepsExistingConfig() throws IOException {
        store.save(BroadcastConfig.builder().motd("Mine").build());
        Files.writeString(legacyFile, "motd: \"Old\"\n");

        assertEquals("Mine", importConfig().motd());
    }

    @Test
    @DisplayName("Uses the default settings when the old file is missing or broken")
    void toleratesMissingOrBrokenFile() throws IOException {
        Files.writeString(legacyFile, "motd: [broken\n");
        assertEquals(BroadcastConfig.DEFAULT_MOTD, importConfig().motd());

        Files.delete(legacyFile);
        Files.delete(store.configFile());
        assertEquals(BroadcastConfig.DEFAULT_MOTD, importConfig().motd());
    }

    private BroadcastConfig importConfig() throws IOException {
        new LegacyConfigImporter(BlbxLogger.noop()).importInto(store, legacyFile);
        return store.load();
    }
}
