package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.DatagramChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * IPv4 UDP multicast transport built on Java NIO {@link DatagramChannel}.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li>Explicit IPv4 sockets ({@link StandardProtocolFamily#INET}) with {@code IP_MULTICAST_IF}
 *       and {@code IP_MULTICAST_TTL} bound to wildcard ephemeral port {@code 0}.</li>
 *   <li>Zero DNS lookups when resolving the numeric IPv4 multicast destination.</li>
 *   <li>Atomic replacement: new channels are opened before replacing and closing old channels,
 *       so a failed open/reconfigure never destroys an active transport set.</li>
 *   <li>Per-interface failures are logged once until that interface works again, so an offline host does
 *       not flood the console on every broadcast cycle.</li>
 *   <li>Lock-free reads during {@link #sendAll(byte[])} and {@link #activeInterfaces()}.</li>
 * </ul>
 */
public final class NioDatagramMulticastTransport implements MulticastTransport {

    private final BlbxLogger logger;
    private final AtomicReference<TransportState> stateRef = new AtomicReference<>(TransportState.EMPTY);
    private final Set<String> failingInterfaces = ConcurrentHashMap.newKeySet();

    public NioDatagramMulticastTransport() {
        this(BlbxLogger.noop());
    }

    public NioDatagramMulticastTransport(BlbxLogger logger) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) throws IOException {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(interfaces, "interfaces must not be null");
        if (interfaces.isEmpty()) {
            throw new IOException("At least one eligible network interface is required to open multicast transport.");
        }

        InetSocketAddress destination = resolveNumericMulticastDestination(config);
        List<InterfaceChannel> opened = new ArrayList<>(interfaces.size());
        IOException lastFailure = null;

        for (NetworkInterfaceDescriptor descriptor : interfaces) {
            if (descriptor == null) {
                continue;
            }
            try {
                InterfaceChannel channel = openChannelForInterface(descriptor, config.ttl());
                opened.add(channel);
            } catch (IOException | RuntimeException exception) {
                IOException wrapped = exception instanceof IOException ioException
                        ? ioException
                        : new IOException("Failed to configure multicast channel on '" + descriptor.name() + "'.", exception);
                lastFailure = wrapped;
                logFailureOnce(
                        descriptor.name(),
                        "Could not open IPv4 multicast channel on interface '" + descriptor.name() + "'.",
                        wrapped
                );
            }
        }

        if (opened.isEmpty()) {
            if (lastFailure != null) {
                throw new IOException("Failed to open any IPv4 multicast channel.", lastFailure);
            }
            throw new IOException("No valid IPv4 multicast channels could be opened.");
        }

        TransportState nextState = new TransportState(destination, List.copyOf(opened));
        TransportState previousState = stateRef.getAndSet(nextState);
        closeQuietlyWithLogging(previousState);
    }

    @Override
    public SendResult sendAll(byte[] payload) throws IOException {
        Objects.requireNonNull(payload, "payload must not be null");
        TransportState current = stateRef.get();
        if (current.channels.isEmpty() || current.destination == null) {
            throw new IOException("Multicast transport has no open channels.");
        }

        ByteBuffer buffer = ByteBuffer.wrap(payload);
        int sent = 0;
        int failed = 0;

        for (InterfaceChannel entry : current.channels) {
            if (!entry.channel.isOpen()) {
                failed++;
                continue;
            }
            try {
                buffer.rewind();
                int written = entry.channel.send(buffer, current.destination);
                if (written != payload.length) {
                    throw new IOException("Short datagram write on '" + entry.descriptor.name()
                            + "': sent " + written + " of " + payload.length + " bytes.");
                }
                sent++;
                failingInterfaces.remove(entry.descriptor.name());
            } catch (ClosedChannelException closed) {
                failed++;
                logger.debug("Skipped multicast send on closed channel '" + entry.descriptor.name() + "'.");
            } catch (IOException | RuntimeException exception) {
                failed++;
                logFailureOnce(
                        entry.descriptor.name(),
                        "Multicast send failed on interface '" + entry.descriptor.name() + "'.",
                        exception
                );
            }
        }

        return new SendResult(sent, failed);
    }

    @Override
    public List<NetworkInterfaceDescriptor> activeInterfaces() {
        TransportState current = stateRef.get();
        if (current.channels.isEmpty()) {
            return List.of();
        }
        List<NetworkInterfaceDescriptor> result = new ArrayList<>(current.channels.size());
        for (InterfaceChannel entry : current.channels) {
            result.add(entry.descriptor);
        }
        return List.copyOf(result);
    }

    @Override
    public void close() throws IOException {
        TransportState previous = stateRef.getAndSet(TransportState.EMPTY);
        failingInterfaces.clear();
        closeChannels(previous.channels);
    }

    private void logFailureOnce(String interfaceName, String message, Throwable cause) {
        if (failingInterfaces.add(interfaceName)) {
            logger.warn(message, cause);
        } else {
            logger.debug(message + " " + cause.getMessage());
        }
    }

    private static InetSocketAddress resolveNumericMulticastDestination(BroadcastConfig config) throws IOException {
        int[] octets = ConfigValidator.parseIpv4Octets(config.multicastAddress());
        if (octets == null) {
            throw new IOException("Invalid numeric IPv4 multicast address: " + config.multicastAddress());
        }
        byte[] raw = new byte[]{
                (byte) octets[0],
                (byte) octets[1],
                (byte) octets[2],
                (byte) octets[3]
        };
        InetAddress address = InetAddress.getByAddress(raw);
        return new InetSocketAddress(address, config.multicastPort());
    }

    private static InterfaceChannel openChannelForInterface(
            NetworkInterfaceDescriptor descriptor,
            int ttl
    ) throws IOException {
        NetworkInterface networkInterface = NetworkInterface.getByName(descriptor.name());
        if (networkInterface == null) {
            throw new IOException("OS network interface no longer exists: " + descriptor.name());
        }

        DatagramChannel channel = null;
        try {
            channel = DatagramChannel.open(StandardProtocolFamily.INET);
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
            channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, ttl);
            channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, networkInterface);
            // Sender sockets do not join the multicast group; binding to wildcard ephemeral port
            // keeps outgoing announcements resilient across DHCP or VPN address renewals. The wildcard must
            // be explicitly IPv4: NeoForge runs with -Djava.net.preferIPv6Addresses=system, which turns the
            // default wildcard into an IPv6 address that IPv4 channels reject.
            channel.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[4]), 0));
            return new InterfaceChannel(descriptor, channel);
        } catch (IOException | RuntimeException exception) {
            if (channel != null) {
                try {
                    channel.close();
                } catch (IOException closeException) {
                    exception.addSuppressed(closeException);
                }
            }
            if (exception instanceof IOException ioException) {
                throw ioException;
            }
            throw new IOException("Failed to open DatagramChannel for '" + descriptor.name() + "'.", exception);
        }
    }

    private void closeQuietlyWithLogging(TransportState state) {
        try {
            closeChannels(state.channels);
        } catch (IOException exception) {
            logger.warn("Error closing replaced multicast channels.", exception);
        }
    }

    private static void closeChannels(List<InterfaceChannel> channels) throws IOException {
        IOException firstError = null;
        for (InterfaceChannel entry : channels) {
            try {
                entry.channel.close();
            } catch (IOException exception) {
                if (firstError == null) {
                    firstError = exception;
                } else {
                    firstError.addSuppressed(exception);
                }
            }
        }
        if (firstError != null) {
            throw firstError;
        }
    }

    private record InterfaceChannel(NetworkInterfaceDescriptor descriptor, DatagramChannel channel) {
    }

    private record TransportState(InetSocketAddress destination, List<InterfaceChannel> channels) {
        private static final TransportState EMPTY = new TransportState(null, List.of());
    }
}
