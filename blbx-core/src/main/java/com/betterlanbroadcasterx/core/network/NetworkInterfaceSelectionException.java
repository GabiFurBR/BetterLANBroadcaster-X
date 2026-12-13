package com.betterlanbroadcasterx.core.network;

/**
 * Thrown when no suitable network interface can be selected for a given configuration.
 */
public final class NetworkInterfaceSelectionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public NetworkInterfaceSelectionException(String message) {
        super(message);
    }

    public NetworkInterfaceSelectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
