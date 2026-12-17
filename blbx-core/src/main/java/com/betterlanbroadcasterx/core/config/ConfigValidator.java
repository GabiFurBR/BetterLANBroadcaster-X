package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure, deterministic, offline validation utilities for {@link BroadcastConfig}.
 */
public final class ConfigValidator {

    public static final String AUTO_VALUE = "auto";

    private ConfigValidator() {
    }

    /**
     * Validates a complete configuration snapshot.
     */
    public static void validate(BroadcastConfig config) {
        if (config == null) {
            throw new ConfigValidationException("Configuration must not be null.");
        }
        validateIntervalMs(config.broadcastIntervalMs());
        validateServerPort(config.serverPort());
        validateMulticastAddress(config.multicastAddress());
        validateMulticastPort(config.multicastPort());
        validateTtl(config.ttl());
        validateNetworkInterface(config.networkInterface());
        validateMotd(config.motd());
        validateLanguage(config.language());
    }

    public static void validateIntervalMs(long intervalMs) {
        if (intervalMs < LanDiscoveryProtocol.MIN_INTERVAL_MS
                || intervalMs > LanDiscoveryProtocol.MAX_INTERVAL_MS) {
            throw new ConfigValidationException(
                    "broadcastIntervalMs must be between "
                            + LanDiscoveryProtocol.MIN_INTERVAL_MS
                            + " and "
                            + LanDiscoveryProtocol.MAX_INTERVAL_MS
                            + ", got: "
                            + intervalMs
            );
        }
    }

    /**
     * Parses and validates an announcement interval typed by an administrator, in milliseconds.
     */
    public static long parseIntervalMs(String rawValue) {
        long parsed;
        try {
            parsed = Long.parseLong(rawValue.trim());
        } catch (NumberFormatException exception) {
            throw new ConfigValidationException("Invalid interval value: '" + rawValue + "'.", exception);
        }
        validateIntervalMs(parsed);
        return parsed;
    }

    /**
     * Validates the configured advertised server port ({@code 0} = auto-detect, {@code 1..65535} = explicit).
     */
    public static void validateServerPort(int port) {
        if (port < 0 || port > LanDiscoveryProtocol.MAX_PORT) {
            throw new ConfigValidationException(
                    "serverPort must be 0 (auto) or between 1 and "
                            + LanDiscoveryProtocol.MAX_PORT
                            + ", got: "
                            + port
            );
        }
    }

    /**
     * Parses a configured server port string supporting both {@code "auto"} and integer values {@code 0..65535}.
     */
    public static int parseServerPort(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new ConfigValidationException("Server port value must not be null or blank.");
        }
        String trimmed = rawValue.trim();
        if (AUTO_VALUE.equalsIgnoreCase(trimmed)) {
            return 0;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(trimmed);
        } catch (NumberFormatException exception) {
            throw new ConfigValidationException("Invalid server port value: '" + rawValue + "'.", exception);
        }
        validateServerPort(parsed);
        return parsed;
    }

    /**
     * Validates an IPv4 multicast address ({@code 224.0.0.0} to {@code 239.255.255.255}) strictly
     * as a numeric dotted-quad without performing DNS resolution.
     */
    public static String validateMulticastAddress(String address) {
        if (address == null || address.isBlank()) {
            throw new ConfigValidationException("multicastAddress must not be null or blank.");
        }
        String trimmed = address.trim();
        int[] octets = parseIpv4Octets(trimmed);
        if (octets == null) {
            throw new ConfigValidationException(
                    "multicastAddress must be a valid dotted-quad IPv4 address, got: '" + address + "'."
            );
        }
        if (octets[0] < 224 || octets[0] > 239) {
            throw new ConfigValidationException(
                    "multicastAddress must be within the IPv4 multicast range 224.0.0.0-239.255.255.255, got: '"
                            + trimmed
                            + "'."
            );
        }
        return trimmed;
    }

    public static void validateMulticastPort(int port) {
        if (port < LanDiscoveryProtocol.MIN_PORT || port > LanDiscoveryProtocol.MAX_PORT) {
            throw new ConfigValidationException(
                    "multicastPort must be between "
                            + LanDiscoveryProtocol.MIN_PORT
                            + " and "
                            + LanDiscoveryProtocol.MAX_PORT
                            + ", got: "
                            + port
            );
        }
    }

    public static void validateTtl(int ttl) {
        if (ttl < LanDiscoveryProtocol.MIN_TTL || ttl > LanDiscoveryProtocol.MAX_TTL) {
            throw new ConfigValidationException(
                    "ttl must be between "
                            + LanDiscoveryProtocol.MIN_TTL
                            + " and "
                            + LanDiscoveryProtocol.MAX_TTL
                            + ", got: "
                            + ttl
            );
        }
    }

    public static String validateNetworkInterface(String networkInterface) {
        if (networkInterface == null || networkInterface.isBlank()) {
            throw new ConfigValidationException("networkInterface must not be null or blank.");
        }
        return networkInterface.trim();
    }

    public static List<String> normalizeExcludes(List<String> excludes) {
        if (excludes == null || excludes.isEmpty()) {
            return List.of();
        }
        Map<String, String> deduplicated = new LinkedHashMap<>();
        for (String entry : excludes) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String trimmed = entry.trim();
            String key = trimmed.toLowerCase(Locale.ROOT);
            deduplicated.putIfAbsent(key, trimmed);
        }
        return List.copyOf(new ArrayList<>(deduplicated.values()));
    }

    public static void validateMotd(String motd) {
        if (motd == null || motd.isBlank()) {
            throw new ConfigValidationException("motd must not be null or blank.");
        }
    }

    public static String validateLanguage(String language) {
        if (language == null || language.isBlank()) {
            throw new ConfigValidationException("language must not be null or blank.");
        }
        String normalized = language.trim().toLowerCase(Locale.ROOT);
        for (int index = 0; index < normalized.length(); index++) {
            char c = normalized.charAt(index);
            boolean valid = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!valid) {
                throw new ConfigValidationException(
                        "language code contains invalid characters: '" + language + "'."
                );
            }
        }
        return normalized;
    }

    /**
     * Parses a strict IPv4 dotted-quad (no leading zeros except single "0", no DNS lookup).
     */
    public static int[] parseIpv4Octets(String candidate) {
        if (candidate == null || candidate.isEmpty()) {
            return null;
        }
        String[] parts = candidate.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return null;
            }
            if (part.length() > 1 && part.charAt(0) == '0') {
                return null;
            }
            int value = 0;
            for (int j = 0; j < part.length(); j++) {
                char c = part.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                value = value * 10 + (c - '0');
            }
            if (value > 255) {
                return null;
            }
            octets[i] = value;
        }
        return octets;
    }
}
