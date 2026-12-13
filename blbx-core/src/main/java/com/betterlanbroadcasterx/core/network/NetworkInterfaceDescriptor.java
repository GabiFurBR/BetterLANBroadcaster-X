package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.ConfigValidator;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable, platform-independent snapshot describing a host network interface.
 *
 * <p>Decouples interface selection policies from {@link java.net.NetworkInterface}, enabling
 * deterministic unit tests and multi-IPv4 matching without querying the host OS.</p>
 */
public record NetworkInterfaceDescriptor(
        String name,
        String displayName,
        List<String> ipv4Addresses,
        boolean up,
        boolean loopback,
        boolean supportsMulticast,
        boolean virtual,
        boolean pointToPoint
) {

    public NetworkInterfaceDescriptor {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Network interface name must not be null or blank.");
        }
        name = name.trim();
        displayName = (displayName == null || displayName.isBlank()) ? name : displayName.trim();
        ipv4Addresses = normalizeIpv4Addresses(ipv4Addresses);
    }

    /**
     * Returns the preferred IPv4 address for display/diagnostics: non-link-local addresses are
     * prioritized ahead of APIPA ({@code 169.254.0.0/16}) addresses.
     */
    public Optional<String> primaryIpv4() {
        for (String address : ipv4Addresses) {
            if (!isLinkLocalIpv4(address)) {
                return Optional.of(address);
            }
        }
        return ipv4Addresses.isEmpty() ? Optional.empty() : Optional.of(ipv4Addresses.get(0));
    }

    public boolean hasUsableIpv4() {
        return !ipv4Addresses.isEmpty();
    }

    /**
     * Returns {@code true} when this interface can carry IPv4 LAN multicast announcements.
     *
     * <p>Virtual and point-to-point adapters are intentionally not rejected here because VPN paths
     * (such as Radmin VPN or ZeroTier) may be valid discovery paths; operators control them via
     * exclusions or explicit selection.</p>
     */
    public boolean isMulticastEligible() {
        return up && !loopback && supportsMulticast && hasUsableIpv4();
    }

    /**
     * Checks whether the given selector (interface name, display name, or any assigned IPv4 address)
     * matches this interface case-insensitively.
     */
    public boolean matchesSelector(String selector) {
        if (selector == null || selector.isBlank()) {
            return false;
        }
        String normalized = selector.trim();
        if (name.equalsIgnoreCase(normalized) || displayName.equalsIgnoreCase(normalized)) {
            return true;
        }
        for (String address : ipv4Addresses) {
            if (address.equalsIgnoreCase(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> normalizeIpv4Addresses(List<String> rawAddresses) {
        if (rawAddresses == null || rawAddresses.isEmpty()) {
            return List.of();
        }
        Set<String> valid = new LinkedHashSet<>();
        for (String candidate : rawAddresses) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            String trimmed = candidate.trim();
            int[] octets = ConfigValidator.parseIpv4Octets(trimmed);
            if (octets != null && octets[0] != 127) {
                valid.add(trimmed);
            }
        }
        return List.copyOf(new ArrayList<>(valid));
    }

    private static boolean isLinkLocalIpv4(String address) {
        int[] octets = Objects.requireNonNull(ConfigValidator.parseIpv4Octets(address));
        return octets[0] == 169 && octets[1] == 254;
    }
}
