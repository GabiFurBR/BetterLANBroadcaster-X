package com.betterlanbroadcasterx.core.admin;

import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;

import java.util.List;

/**
 * Immutable diagnostic snapshot of discovered, selected, and excluded IPv4 network interfaces.
 */
public record InterfaceDiagnostics(
        List<NetworkInterfaceDescriptor> discovered,
        List<NetworkInterfaceDescriptor> selected,
        List<NetworkInterfaceDescriptor> excluded,
        String selectionError
) {

    public InterfaceDiagnostics {
        discovered = discovered == null ? List.of() : List.copyOf(discovered);
        selected = selected == null ? List.of() : List.copyOf(selected);
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
    }

    public boolean hasSelectionError() {
        return selectionError != null && !selectionError.isBlank();
    }
}
