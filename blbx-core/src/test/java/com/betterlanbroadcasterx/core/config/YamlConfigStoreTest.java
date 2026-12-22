package com.betterlanbroadcasterx.core.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlConfigStoreTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Creates default commented config.yml atomically when missing and leaves no temp files")
    void createsDefaultConfigWhenMissing() throws IOException {
        Path configFile = tempDir.resolve("nested/config.yml");
        YamlConfigStore store = new YamlConfigStore(configFile);

        BroadcastConfig loaded = store.load();

        assertEquals(BroadcastConfig.defaults(), loaded);
        assertTrue(Files.exists(configFile));
        String content = Files.readString(configFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("# BetterLANBroadcasterX (BLBX) - Configuration"));
        assertEquals(1L, countRegularFiles(configFile.getParent()));
    }

    @Test
    @DisplayName("Saves and reloads full configuration synchronously and asynchronously")
    void savesAndReloadsConfiguration() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        AtomicBoolean ranOnExecutor = new AtomicBoolean(false);
        YamlConfigStore store = new YamlConfigStore(configFile, runnable -> {
            ranOnExecutor.set(true);
            runnable.run();
        });

        BroadcastConfig custom = BroadcastConfig.builder()
                .broadcastEnabled(true)
                .broadcastIntervalMs(2500L)
                .serverPort(25577)
                .multicastAddress("239.10.20.30")
                .multicastPort(4446)
                .ttl(2)
                .networkInterface("Radmin VPN")
                .networkInterfaceExcludes(List.of("docker0", "172.17.0.1"))
                .motd("Meu Servidor [{online}/{max}]")
                .debug(true)
                .language("br")
                .metricsEnabled(false)
                .build();

        store.saveAsync(custom).join();
        assertTrue(ranOnExecutor.get());

        BroadcastConfig reloaded = store.reload();
        assertEquals(custom, reloaded);
        assertEquals(1L, countRegularFiles(tempDir));
    }

    @Test
    @DisplayName("Preserves existing comments and unknown user keys across saves")
    void preservesExistingCommentsAndUnknownKeys() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        String userYaml = """
                # Custom operator comment that must stay intact
                language: br
                debug: false
                broadcast-enabled: false
                broadcast-delay-ms: 1500
                broadcast-port: auto
                network-interface: auto
                network-interface-exclude:
                  - docker0
                motd: "Original MOTD"
                # User extra key should not be lost
                custom-operator-note: "preserve-this-value"
                """;
        Files.writeString(configFile, userYaml, StandardCharsets.UTF_8);

        YamlConfigStore store = new YamlConfigStore(configFile);
        BroadcastConfig loaded = store.load();
        assertEquals("br", loaded.language());
        assertEquals(0, loaded.serverPort());
        assertTrue(loaded.isAutoPort());
        assertEquals(List.of("docker0"), loaded.networkInterfaceExcludes());
        assertEquals("Original MOTD", loaded.motd());

        BroadcastConfig updated = loaded.toBuilder()
                .broadcastEnabled(true)
                .motd("Updated MOTD")
                .build();
        store.save(updated);

        String savedText = Files.readString(configFile, StandardCharsets.UTF_8);
        assertTrue(savedText.contains("# Custom operator comment that must stay intact"));
        assertTrue(savedText.contains("custom-operator-note"));
        assertTrue(savedText.contains("preserve-this-value"));

        BroadcastConfig reloaded = store.reload();
        assertTrue(reloaded.broadcastEnabled());
        assertEquals("Updated MOTD", reloaded.motd());
    }

    @Test
    @DisplayName("Rejects malformed YAML syntax without overwriting or modifying user file on disk")
    void rejectsMalformedYamlWithoutOverwritingFile() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        String brokenYaml = "motd: [unclosed bracket\nbroadcast-port: 25565\n";
        Files.writeString(configFile, brokenYaml, StandardCharsets.UTF_8);

        YamlConfigStore store = new YamlConfigStore(configFile);
        assertThrows(IOException.class, store::load);
        assertThrows(IOException.class, () -> store.save(BroadcastConfig.defaults()));
        assertEquals(brokenYaml, Files.readString(configFile, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Rejects non-mapping YAML root without overwriting user file on disk")
    void rejectsNonMappingYamlWithoutOverwritingFile() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        String sequenceRoot = "- item1\n- item2\n";
        Files.writeString(configFile, sequenceRoot, StandardCharsets.UTF_8);

        YamlConfigStore store = new YamlConfigStore(configFile);
        assertThrows(IOException.class, store::load);
        assertEquals(sequenceRoot, Files.readString(configFile, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Rejects invalid config values and wrong YAML types without overwriting user file")
    void rejectsInvalidValuesWithoutOverwritingFile() throws IOException {
        List<String> invalidConfigs = List.of(
                "broadcast-port: 70000\n",
                "broadcast-delay-ms: 10\n",
                "ttl: 0\n",
                "multicast-address: \"192.168.1.1\"\n",
                "broadcast-enabled: \"maybe\"\n",
                "broadcast-delay-ms: \"fast\"\n",
                "network-interface-exclude: 12345\n",
                "motd: \"   \"\n"
        );

        int index = 0;
        for (String invalidYaml : invalidConfigs) {
            Path file = tempDir.resolve("invalid-" + (index++) + ".yml");
            Files.writeString(file, invalidYaml, StandardCharsets.UTF_8);
            YamlConfigStore store = new YamlConfigStore(file);

            assertThrows(ConfigValidationException.class, store::load,
                    "Expected ConfigValidationException for: " + invalidYaml);
            assertEquals(invalidYaml, Files.readString(file, StandardCharsets.UTF_8),
                    "Invalid user file must remain untouched on disk.");
        }
    }

    @Test
    @DisplayName("Applies safe defaults for missing optional keys in partial/legacy config without overwriting disk")
    void appliesDefaultsForMissingKeysWithoutOverwriting() throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        String partialYaml = "motd: \"Legacy Server\"\nbroadcast-port: 25566\n";
        Files.writeString(configFile, partialYaml, StandardCharsets.UTF_8);

        YamlConfigStore store = new YamlConfigStore(configFile);
        BroadcastConfig loaded = store.load();

        assertEquals("Legacy Server", loaded.motd());
        assertEquals(25566, loaded.serverPort());
        assertTrue(loaded.broadcastEnabled());
        assertEquals(1500L, loaded.broadcastIntervalMs());
        assertEquals("224.0.2.60", loaded.multicastAddress());
        assertEquals(4445, loaded.multicastPort());
        assertEquals(1, loaded.ttl());
        assertEquals("auto", loaded.networkInterface());
        assertEquals(partialYaml, Files.readString(configFile, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Never adds options the bundled template does not have, and uses the given defaults for missing ones")
    void supportsTemplatesWithFewerOptions() throws IOException {
        Path configFile = tempDir.resolve("reduced.yml");
        BroadcastConfig defaults = BroadcastConfig.builder().motd("{player} - {world}").build();
        YamlConfigStore store = new YamlConfigStore(configFile, Runnable::run, "/reduced-config.yml", defaults);

        store.save(store.load().toBuilder().broadcastEnabled(false).motd("Hi").ttl(5).build());

        assertEquals("""
                # Fewer options than config.yml.
                broadcast-enabled: false
                motd: Hi
                """, Files.readString(configFile, StandardCharsets.UTF_8).replace("\r\n", "\n"));

        String special = "&a{player}: \"x\" #1 ' %";
        store.save(defaults.toBuilder().motd(special).build());
        assertEquals(special, store.load().motd());

        Files.writeString(configFile, "broadcast-enabled: true\nttl: 3\n", StandardCharsets.UTF_8);
        BroadcastConfig partial = store.load();
        assertEquals("{player} - {world}", partial.motd());
        assertEquals(3, partial.ttl());

        store.save(partial);
        assertEquals(3, store.load().ttl(), "An option added by hand must survive a save.");
    }

    private static long countRegularFiles(Path directory) throws IOException {
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }
}
