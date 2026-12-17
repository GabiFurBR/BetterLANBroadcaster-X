package com.betterlanbroadcasterx.core.update;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModrinthUpdateSourceTest {

    @Test
    @DisplayName("Reads stable releases from a Modrinth response")
    void parsesReleases() throws IOException {
        String json = """
                [{"game_versions":["26.4","1.18"],"loaders":["paper"],"id":"AbC123","featured":false,
                "name":"BLBX \\"2.3.0\\": caf\\u00e9 {x}","version_number":"2.3.0","changelog_url":null,"downloads":1,
                "version_type":"release","files":[{"hashes":{"sha1":"2a6d"},"size":753878}],"dependencies":[]},
                {"id":"Beta01","version_number":"2.4.0","version_type":"beta"}]""";

        assertEquals(
                List.of(new PublishedVersion(
                        "2.3.0",
                        "https://modrinth.com/plugin/betterlanbroadcaster-x/version/AbC123"
                )),
                ModrinthUpdateSource.parse(json.getBytes(StandardCharsets.UTF_8))
        );
        assertTrue(ModrinthUpdateSource.parse("[]".getBytes(StandardCharsets.UTF_8)).isEmpty());
    }

    @Test
    @DisplayName("Reports an unreadable response as an I/O failure")
    void rejectsInvalidResponse() {
        assertThrows(IOException.class,
                () -> ModrinthUpdateSource.parse("<html>[oops".getBytes(StandardCharsets.UTF_8)));
    }

    @ParameterizedTest
    @CsvSource({
            "1.21.11-R0.1-SNAPSHOT, 1.21.11",
            "26.2.build.123-stable, 26.2",
            "26.4, 26.4"
    })
    @DisplayName("Asks only for releases that support the running Minecraft version")
    void filtersByMinecraftVersion(String platformVersion, String expected) {
        String query = new ModrinthUpdateSource("paper", platformVersion).uri().getQuery();

        assertTrue(query.contains("loaders=[\"paper\"]"), query);
        assertTrue(query.endsWith("game_versions=[\"" + expected + "\"]"), query);
    }

    @Test
    @DisplayName("Proxies are not filtered by Minecraft version")
    void proxiesHaveNoMinecraftFilter() {
        assertFalse(new ModrinthUpdateSource("velocity", null).uri().getQuery().contains("game_versions"));
    }
}
