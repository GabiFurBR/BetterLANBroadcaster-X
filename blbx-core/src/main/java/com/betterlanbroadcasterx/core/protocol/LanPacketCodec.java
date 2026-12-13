package com.betterlanbroadcasterx.core.protocol;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.Objects;

/**
 * Deterministic encoder and decoder for the native Minecraft LAN discovery packet format:
 * {@code [MOTD]<motd>[/MOTD][AD]<port>[/AD]} encoded in UTF-8.
 *
 * <p>On encoding, reserved protocol markers and C0/DEL control characters are stripped from the MOTD,
 * and the MOTD is truncated on UTF-8 code-point boundaries (avoiding trailing dangling section signs
 * {@code §}) so the encoded datagram stays within the configured byte budget.</p>
 */
public final class LanPacketCodec {

    private static final char SECTION_SIGN = '\u00A7';
    private static final int MOTD_OPEN_BYTES =
            LanDiscoveryProtocol.MOTD_OPEN.getBytes(LanDiscoveryProtocol.CHARSET).length;

    private final int maxPacketBytes;

    public LanPacketCodec() {
        this(LanDiscoveryProtocol.DEFAULT_MAX_PACKET_BYTES);
    }

    public LanPacketCodec(int maxPacketBytes) {
        int minimumRequiredBytes = (LanDiscoveryProtocol.MOTD_OPEN
                + LanDiscoveryProtocol.MOTD_CLOSE
                + LanDiscoveryProtocol.AD_OPEN
                + LanDiscoveryProtocol.MAX_PORT
                + LanDiscoveryProtocol.AD_CLOSE).getBytes(LanDiscoveryProtocol.CHARSET).length;
        if (maxPacketBytes < minimumRequiredBytes) {
            throw new ProtocolException(
                    "maxPacketBytes must be at least " + minimumRequiredBytes + ", got: " + maxPacketBytes
            );
        }
        this.maxPacketBytes = maxPacketBytes;
    }

    public int maxPacketBytes() {
        return maxPacketBytes;
    }

    /**
     * Encodes the given packet into its UTF-8 wire representation.
     */
    public byte[] encode(LanBroadcastPacket packet) {
        return encodeToString(packet).getBytes(LanDiscoveryProtocol.CHARSET);
    }

    /**
     * Formats, sanitizes, and truncates the given packet into the wire string format.
     */
    public String encodeToString(LanBroadcastPacket packet) {
        Objects.requireNonNull(packet, "packet must not be null");

        String sanitizedMotd = sanitizeMotd(packet.motd());
        String suffix = LanDiscoveryProtocol.MOTD_CLOSE
                + LanDiscoveryProtocol.AD_OPEN
                + packet.port()
                + LanDiscoveryProtocol.AD_CLOSE;

        int suffixBytes = suffix.getBytes(LanDiscoveryProtocol.CHARSET).length;
        int availableMotdBytes = maxPacketBytes - MOTD_OPEN_BYTES - suffixBytes;
        String boundedMotd = truncateUtf8Safely(sanitizedMotd, Math.max(0, availableMotdBytes));

        return LanDiscoveryProtocol.MOTD_OPEN + boundedMotd + suffix;
    }

    /**
     * Decodes a UTF-8 wire payload into a validated {@link LanBroadcastPacket}.
     *
     * <p>Invalid UTF-8 byte sequences are rejected with {@link ProtocolException}.</p>
     */
    public LanBroadcastPacket decode(byte[] payload) {
        if (payload == null || payload.length == 0) {
            throw new ProtocolException("Payload must not be null or empty.");
        }
        if (payload.length > maxPacketBytes) {
            throw new ProtocolException(
                    "Payload size " + payload.length + " exceeds maximum allowed bytes " + maxPacketBytes + "."
            );
        }

        CharsetDecoder decoder = LanDiscoveryProtocol.CHARSET.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            CharBuffer decoded = decoder.decode(ByteBuffer.wrap(payload));
            return decode(decoded.toString());
        } catch (CharacterCodingException exception) {
            throw new ProtocolException("Payload contains invalid UTF-8 bytes.", exception);
        }
    }

    /**
     * Decodes a wire-formatted string into a validated {@link LanBroadcastPacket}.
     */
    public LanBroadcastPacket decode(String payload) {
        if (payload == null || payload.isEmpty()) {
            throw new ProtocolException("Payload string must not be null or empty.");
        }

        byte[] utf8Bytes = payload.getBytes(LanDiscoveryProtocol.CHARSET);
        if (utf8Bytes.length > maxPacketBytes) {
            throw new ProtocolException(
                    "Payload size " + utf8Bytes.length + " exceeds maximum allowed bytes " + maxPacketBytes + "."
            );
        }

        if (!payload.startsWith(LanDiscoveryProtocol.MOTD_OPEN)) {
            throw new ProtocolException("Payload must start with " + LanDiscoveryProtocol.MOTD_OPEN + ".");
        }
        if (!payload.endsWith(LanDiscoveryProtocol.AD_CLOSE)) {
            throw new ProtocolException("Payload must end with " + LanDiscoveryProtocol.AD_CLOSE + ".");
        }

        String middleSeparator = LanDiscoveryProtocol.MOTD_CLOSE + LanDiscoveryProtocol.AD_OPEN;
        int separatorIndex = payload.indexOf(middleSeparator, LanDiscoveryProtocol.MOTD_OPEN.length());
        if (separatorIndex < 0) {
            throw new ProtocolException("Payload is missing " + middleSeparator + " delimiter.");
        }

        String motd = payload.substring(LanDiscoveryProtocol.MOTD_OPEN.length(), separatorIndex);
        if (containsProtocolMarker(motd)) {
            throw new ProtocolException("Decoded MOTD contains nested reserved protocol markers.");
        }

        int portStart = separatorIndex + middleSeparator.length();
        int portEnd = payload.length() - LanDiscoveryProtocol.AD_CLOSE.length();
        String portRaw = payload.substring(portStart, portEnd);
        if (portRaw.isEmpty() || !isAsciiDigitsOnly(portRaw)) {
            throw new ProtocolException("Invalid port field in payload: '" + portRaw + "'.");
        }

        int port;
        try {
            port = Integer.parseInt(portRaw);
        } catch (NumberFormatException exception) {
            throw new ProtocolException("Port value overflows integer range: '" + portRaw + "'.", exception);
        }

        return new LanBroadcastPacket(motd, port);
    }

    /**
     * Removes reserved protocol markers (case-insensitive) and control characters ({@code < 0x20} or {@code 0x7F}).
     */
    public static String sanitizeMotd(String rawMotd) {
        if (rawMotd == null || rawMotd.isEmpty()) {
            return "";
        }

        StringBuilder result = new StringBuilder(rawMotd.length());
        for (int index = 0; index < rawMotd.length(); ) {
            char current = rawMotd.charAt(index);
            int markerLength = matchProtocolMarkerLength(rawMotd, index);
            if (markerLength > 0) {
                index += markerLength;
                continue;
            }
            if (current < 0x20 || current == 0x7F) {
                index++;
                continue;
            }
            result.append(current);
            index++;
        }
        return result.toString();
    }

    /**
     * Truncates a string to at most {@code maxBytes} in UTF-8 without splitting surrogate pairs or
     * multibyte code points, and strips a trailing dangling {@code §} formatting prefix if truncation
     * cuts right after it.
     */
    public static String truncateUtf8Safely(String value, int maxBytes) {
        if (value == null || value.isEmpty() || maxBytes <= 0) {
            return "";
        }
        if (value.getBytes(LanDiscoveryProtocol.CHARSET).length <= maxBytes) {
            return value;
        }

        StringBuilder result = new StringBuilder(value.length());
        int bytes = 0;
        for (int index = 0; index < value.length(); ) {
            int codePoint = value.codePointAt(index);
            int charCount = Character.charCount(codePoint);
            int codePointBytes = utf8Length(codePoint);
            if (bytes + codePointBytes > maxBytes) {
                break;
            }
            result.appendCodePoint(codePoint);
            bytes += codePointBytes;
            index += charCount;
        }

        while (result.length() > 0 && result.charAt(result.length() - 1) == SECTION_SIGN) {
            result.deleteCharAt(result.length() - 1);
        }

        return result.toString();
    }

    private static boolean containsProtocolMarker(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (matchProtocolMarkerLength(value, index) > 0) {
                return true;
            }
        }
        return false;
    }

    private static int matchProtocolMarkerLength(String text, int offset) {
        if (text.charAt(offset) != '[') {
            return 0;
        }
        if (regionMatchesIgnoreCase(text, offset, LanDiscoveryProtocol.MOTD_OPEN)) {
            return LanDiscoveryProtocol.MOTD_OPEN.length();
        }
        if (regionMatchesIgnoreCase(text, offset, LanDiscoveryProtocol.MOTD_CLOSE)) {
            return LanDiscoveryProtocol.MOTD_CLOSE.length();
        }
        if (regionMatchesIgnoreCase(text, offset, LanDiscoveryProtocol.AD_OPEN)) {
            return LanDiscoveryProtocol.AD_OPEN.length();
        }
        if (regionMatchesIgnoreCase(text, offset, LanDiscoveryProtocol.AD_CLOSE)) {
            return LanDiscoveryProtocol.AD_CLOSE.length();
        }
        return 0;
    }

    private static boolean regionMatchesIgnoreCase(String text, int offset, String token) {
        return offset + token.length() <= text.length()
                && text.regionMatches(true, offset, token, 0, token.length());
    }

    private static boolean isAsciiDigitsOnly(String value) {
        for (int index = 0; index < value.length(); index++) {
            char c = value.charAt(index);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static int utf8Length(int codePoint) {
        if (codePoint <= 0x7F) {
            return 1;
        }
        if (codePoint <= 0x7FF) {
            return 2;
        }
        if (codePoint <= 0xFFFF) {
            return 3;
        }
        return 4;
    }
}
