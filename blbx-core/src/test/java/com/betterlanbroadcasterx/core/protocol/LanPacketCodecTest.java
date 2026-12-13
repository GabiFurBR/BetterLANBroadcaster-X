package com.betterlanbroadcasterx.core.protocol;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanPacketCodecTest {

    private final LanPacketCodec codec = new LanPacketCodec();

    @Test
    @DisplayName("Protocol constants must match vanilla Minecraft and original BLB specification")
    void protocolConstantsRemainUnchanged() {
        assertEquals("224.0.2.60", LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS);
        assertEquals(4445, LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT);
        assertEquals(1, LanDiscoveryProtocol.DEFAULT_TTL);
        assertEquals(1_500L, LanDiscoveryProtocol.DEFAULT_INTERVAL_MS);
        assertEquals(StandardCharsets.UTF_8, LanDiscoveryProtocol.CHARSET);
        assertEquals("[MOTD]", LanDiscoveryProtocol.MOTD_OPEN);
        assertEquals("[/MOTD]", LanDiscoveryProtocol.MOTD_CLOSE);
        assertEquals("[AD]", LanDiscoveryProtocol.AD_OPEN);
        assertEquals("[/AD]", LanDiscoveryProtocol.AD_CLOSE);
    }

    @Test
    @DisplayName("Encodes and decodes standard ASCII packet in exact Minecraft LAN format")
    void encodesAndDecodesStandardPacket() {
        LanBroadcastPacket packet = new LanBroadcastPacket("My Minecraft Server", 25565);

        String wireString = codec.encodeToString(packet);
        assertEquals("[MOTD]My Minecraft Server[/MOTD][AD]25565[/AD]", wireString);

        byte[] wireBytes = codec.encode(packet);
        assertArrayEquals(wireString.getBytes(StandardCharsets.UTF_8), wireBytes);

        LanBroadcastPacket decoded = codec.decode(wireBytes);
        assertEquals(packet, decoded);
    }

    @Test
    @DisplayName("Preserves UTF-8 characters including accents, CJK, Cyrillic, emojis, and legacy color codes")
    void roundTripsUtf8AndSpecialCharacters() {
        String motd = "\u00A7aServidor \u00A7lBR \u2014 A\u00E7\u00E3o & \u6211\u7684\u4E16\u754C \u041F\u0440\u0438\u0432\u0435\u0442 \uD83D\uDE80\u2694\uFE0F [10/100]";
        LanBroadcastPacket packet = new LanBroadcastPacket(motd, 19132);

        byte[] encoded = codec.encode(packet);
        LanBroadcastPacket decoded = codec.decode(encoded);

        assertEquals(motd, decoded.motd());
        assertEquals(19132, decoded.port());
    }

    @Test
    @DisplayName("Handles empty MOTD while keeping valid wire structure")
    void encodesAndDecodesEmptyMotd() {
        LanBroadcastPacket packet = new LanBroadcastPacket("", 25565);

        String wire = codec.encodeToString(packet);
        assertEquals("[MOTD][/MOTD][AD]25565[/AD]", wire);
        assertEquals(packet, codec.decode(wire));
    }

    @Test
    @DisplayName("Strips reserved protocol markers (case-insensitive) and control characters on encode")
    void sanitizesMarkersAndControlCharacters() {
        String dirty = "Hello [MOTD]world[/motd]\r\n[Ad]9999[/AD]\t\u0000Clean\u007F!";
        LanBroadcastPacket packet = new LanBroadcastPacket(dirty, 25565);

        String wire = codec.encodeToString(packet);
        assertEquals("[MOTD]Hello world9999Clean![/MOTD][AD]25565[/AD]", wire);
        assertEquals(new LanBroadcastPacket("Hello world9999Clean!", 25565), codec.decode(wire));
    }

    @Test
    @DisplayName("Truncates oversized multibyte UTF-8 MOTD safely on code-point boundaries without dangling section sign")
    void truncatesUtf8SafelyWithoutDanglingSectionSign() {
        LanPacketCodec tightCodec = new LanPacketCodec(40);
        // "[MOTD]" (6) + "[/MOTD][AD]25565[/AD]" (21) = 27 bytes overhead -> 13 bytes available for MOTD.
        // 11 ASCII chars ('a') + '§' (2 UTF-8 bytes) = 13 bytes, so 'a'x11 + "§a" would cut right after '§'.
        String withTrailingSection = "aaaaaaaaaaa\u00A7a";
        byte[] encoded = tightCodec.encode(new LanBroadcastPacket(withTrailingSection, 25565));

        assertTrue(encoded.length <= 40);
        LanBroadcastPacket decoded = tightCodec.decode(encoded);
        assertEquals("aaaaaaaaaaa", decoded.motd());
        assertFalse(decoded.motd().endsWith("\u00A7"));

        // 4-byte emoji truncation test: 4 emojis = 16 bytes -> only 3 emojis (12 bytes) fit in 13 bytes.
        String emojis = "\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80";
        byte[] encodedEmojis = tightCodec.encode(new LanBroadcastPacket(emojis, 25565));
        assertTrue(encodedEmojis.length <= 40);
        assertEquals("\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80", tightCodec.decode(encodedEmojis).motd());
    }

    @ParameterizedTest
    @ValueSource(ints = {-100, -1, 0, 65_536, 100_000})
    @DisplayName("Rejects invalid port values in packet construction")
    void rejectsInvalidPortsInPacket(int invalidPort) {
        assertThrows(ProtocolException.class, () -> new LanBroadcastPacket("Server", invalidPort));
    }

    @Test
    @DisplayName("Rejects null MOTD in packet construction")
    void rejectsNullMotd() {
        assertThrows(ProtocolException.class, () -> new LanBroadcastPacket(null, 25565));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "plain text",
            "[MOTD]Server[/MOTD]",
            "[MOTD]Server[/MOTD][AD]25565",
            "[MOTD]Server[/MOTD][AD]25565[/AD]extra",
            "prefix[MOTD]Server[/MOTD][AD]25565[/AD]",
            "[MOTD]Server[/MOTD][AD][/AD]",
            "[MOTD]Server[/MOTD][AD]0[/AD]",
            "[MOTD]Server[/MOTD][AD]-1[/AD]",
            "[MOTD]Server[/MOTD][AD]65536[/AD]",
            "[MOTD]Server[/MOTD][AD]999999999999999[/AD]",
            "[MOTD]Server[/MOTD][AD]abc[/AD]",
            "[MOTD]Server[/MOTD][AD] 25565 [/AD]",
            "[MOTD]Nested [AD]1234[/MOTD][AD]25565[/AD]"
    })
    @DisplayName("Rejects malformed or invalid wire payloads on decode")
    void rejectsMalformedWirePayloads(String malformed) {
        assertThrows(ProtocolException.class, () -> codec.decode(malformed));
    }

    @Test
    @DisplayName("Rejects null, empty, oversized, and invalid UTF-8 byte payloads")
    void rejectsInvalidBytePayloads() {
        assertThrows(ProtocolException.class, () -> codec.decode((byte[]) null));
        assertThrows(ProtocolException.class, () -> codec.decode(new byte[0]));

        byte[] invalidUtf8 = new byte[]{'[', 'M', 'O', 'T', 'D', ']', (byte) 0xFF, (byte) 0xFE, '[', '/', 'M', 'O', 'T', 'D', ']', '[', 'A', 'D', ']', '2', '5', '5', '6', '5', '[', '/', 'A', 'D', ']'};
        assertThrows(ProtocolException.class, () -> codec.decode(invalidUtf8));

        byte[] oversized = new byte[LanDiscoveryProtocol.DEFAULT_MAX_PACKET_BYTES + 1];
        assertThrows(ProtocolException.class, () -> codec.decode(oversized));
    }

    @Test
    @DisplayName("Rejects codec maxPacketBytes smaller than protocol envelope overhead")
    void rejectsTooSmallMaxPacketBytes() {
        assertThrows(ProtocolException.class, () -> new LanPacketCodec(10));
    }
}
