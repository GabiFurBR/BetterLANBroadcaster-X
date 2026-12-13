package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.ConfigValidator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic selection policy for automatic, manual, and excluded IPv4 multicast interfaces.
 *
 * <p>Supports matching by interface name, display name (including names containing spaces), or
 * any non-loopback IPv4 address assigned to the interface.</p>
 */
public final class NetworkInterfaceSelector {

    /**
     * Selects eligible network interfaces according to {@code configuredSelector} and {@code excludes}.
     *
     * @param candidates         discovered host interfaces
     * @param configuredSelector {@code "auto"} or a manual interface name, display name, or IPv4 address
     * @param excludes           list of interface names, display names, or IPv4 addresses to exclude
     * @return non-empty immutable list of selected interfaces
     * @throws NetworkInterfaceSelectionException if no suitable interface matches the criteria
     */
    public List<NetworkInterfaceDescriptor> select(
            List<NetworkInterfaceDescriptor> candidates,
            String configuredSelector,
            List<String> excludes
    ) {
        Objects.requireNonNull(candidates, "candidates must not be null");
        String normalizedSelector = ConfigValidator.validateNetworkInterface(configuredSelector);
        List<String> normalizedExcludes = ConfigValidator.normalizeExcludes(excludes);

        if (ConfigValidator.AUTO_VALUE.equalsIgnoreCase(normalizedSelector)) {
            return selectAuto(candidates, normalizedExcludes);
        }
        return selectManual(candidates, normalizedSelector, normalizedExcludes);
    }

    private List<NetworkInterfaceDescriptor> selectAuto(
            List<NetworkInterfaceDescriptor> candidates,
            List<String> excludes
    ) {
        List<NetworkInterfaceDescriptor> selected = new ArrayList<>();
        Set<String> seenNames = new HashSet<>();

        for (NetworkInterfaceDescriptor descriptor : candidates) {
            if (descriptor == null) {
                continue;
            }
            if (!seenNames.add(descriptor.name().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (!descriptor.isMulticastEligible()) {
                continue;
            }
            if (isExcluded(descriptor, excludes)) {
                continue;
            }
            selected.add(descriptor);
        }

        if (selected.isEmpty()) {
            throw new NetworkInterfaceSelectionException(
                    "No eligible IPv4 multicast interfaces remain after applying exclusions."
            );
        }
        return List.copyOf(selected);
    }

    private List<NetworkInterfaceDescriptor> selectManual(
            List<NetworkInterfaceDescriptor> candidates,
            String selector,
            List<String> excludes
    ) {
        NetworkInterfaceDescriptor match = null;
        for (NetworkInterfaceDescriptor descriptor : candidates) {
            if (descriptor != null && descriptor.matchesSelector(selector)) {
                match = descriptor;
                break;
            }
        }

        if (match == null) {
            throw new NetworkInterfaceSelectionException("Configured network interface not found: " + selector);
        }
        if (isExcluded(match, excludes)) {
            throw new NetworkInterfaceSelectionException("Configured network interface is excluded: " + selector);
        }
        if (!match.isMulticastEligible()) {
            throw new NetworkInterfaceSelectionException(
                    "Selected network interface is not eligible for IPv4 multicast: " + selector
            );
        }

        return List.of(match);
    }

    public boolean isExcluded(NetworkInterfaceDescriptor descriptor, List<String> excludes) {
        Objects.requireNonNull(descriptor, "descriptor must not be null");
        if (excludes == null || excludes.isEmpty()) {
            return false;
        }
        for (String excluded : excludes) {
            if (descriptor.matchesSelector(excluded)) {
                return true;
            }
        }
        return false;
    }
}
