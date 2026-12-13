package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;

/**
 * Default {@link NetworkInterfaceProvider} backed by the JVM's {@link NetworkInterface} API.
 *
 * <p>Collects all non-loopback IPv4 addresses per host interface and isolates per-interface
 * {@link SocketException} failures so one misbehaving virtual adapter cannot abort enumeration.</p>
 */
public final class JvmNetworkInterfaceProvider implements NetworkInterfaceProvider {

    private final BlbxLogger logger;

    public JvmNetworkInterfaceProvider() {
        this(BlbxLogger.noop());
    }

    public JvmNetworkInterfaceProvider(BlbxLogger logger) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public List<NetworkInterfaceDescriptor> listInterfaces() throws IOException {
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        if (interfaces == null) {
            return List.of();
        }

        List<NetworkInterfaceDescriptor> descriptors = new ArrayList<>();
        while (interfaces.hasMoreElements()) {
            NetworkInterface nic = interfaces.nextElement();
            String name = nic.getName();
            if (name == null || name.isBlank()) {
                continue;
            }
            try {
                List<String> ipv4s = extractNonLoopbackIpv4Addresses(nic);
                descriptors.add(new NetworkInterfaceDescriptor(
                        name,
                        nic.getDisplayName(),
                        ipv4s,
                        nic.isUp(),
                        nic.isLoopback(),
                        nic.supportsMulticast(),
                        nic.isVirtual(),
                        nic.isPointToPoint()
                ));
            } catch (SocketException exception) {
                logger.warn("Skipping network interface '" + name + "' due to socket query error.", exception);
            }
        }
        return List.copyOf(descriptors);
    }

    private static List<String> extractNonLoopbackIpv4Addresses(NetworkInterface nic) {
        List<String> result = new ArrayList<>();
        Enumeration<InetAddress> addresses = nic.getInetAddresses();
        while (addresses.hasMoreElements()) {
            InetAddress address = addresses.nextElement();
            if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                result.add(address.getHostAddress());
            }
        }
        return result;
    }
}
