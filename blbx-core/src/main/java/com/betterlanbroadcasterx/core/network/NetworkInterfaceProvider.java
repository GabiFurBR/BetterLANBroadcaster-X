package com.betterlanbroadcasterx.core.network;

import java.io.IOException;
import java.util.List;

/**
 * SPI port supplying host network interface descriptors to the core selection policy.
 *
 * <p>Implementations must never be invoked on a Minecraft server/region main thread during
 * administrative commands because OS interface enumeration can block.</p>
 */
@FunctionalInterface
public interface NetworkInterfaceProvider {

    /**
     * Enumerates currently available host network interfaces.
     */
    List<NetworkInterfaceDescriptor> listInterfaces() throws IOException;
}
