package com.betterlanbroadcasterx.core.network;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.io.IOException;
import java.net.Inet6Address;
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
 *   <li>Optional second group for IPv6 listeners. It is only used where IPv6 works and never counts as a failure.</li>
 *   <li>Atomic replacement: new channels are opened before replacing and closing old channels,
 *       so a failed open/reconfigure never destroys an active transport set.</li>
 *   <li>Per-interface failures are logged once until that interface works again, so an offline host does
 *       not flood the console on every broadcast cycle.</li>
 *   <li>Lock-free reads during {@link #sendAll(byte[])} and {@link #activeInterfaces()}.</li>
 * </ul>
 */
public final class NioDatagramMulticastTransport implements MulticastTransport {

    private final BlbxLogger logger;
    private final Inet6Address ipv6Group;
    private final AtomicReference<TransportState> stateRef = new AtomicReference<>(TransportState.EMPTY);
    private final Set<String> failingInterfaces = ConcurrentHashMap.newKeySet();

    public NioDatagramMulticastTransport() {
        this(BlbxLogger.noop());
    }

    public NioDatagramMulticastTransport(BlbxLogger logger) {
        this(logger, null);
    }

    /**
     * @param ipv6Group IPv6 group that also receives every announcement, or {@code null} for none
     */
    public NioDatagramMulticastTransport(BlbxLogger logger, Inet6Address ipv6Group) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.ipv6Group = ipv6Group;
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
                DatagramChannel channel = openChannel(descriptor, config.ttl(), destination.getAddress());
                opened.add(new InterfaceChannel(descriptor, channel, openIpv6Channel(descriptor, config.ttl())));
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
            sendIpv6(entry, buffer, current.destination.getPort());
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

    /**
     * @return {@code null} when this interface or the JVM has no IPv6
     */
    private DatagramChannel openIpv6Channel(NetworkInterfaceDescriptor descriptor, int ttl) {
        if (ipv6Group == null) {
            return null;
        }
        try {
            return openChannel(descriptor, ttl, ipv6Group);
        } catch (IOException | RuntimeException exception) {
            logger.debug("No IPv6 multicast on interface '" + descriptor.name() + "': " + exception.getMessage());
            return null;
        }
    }

    private void sendIpv6(InterfaceChannel entry, ByteBuffer buffer, int port) {
        if (entry.ipv6Channel == null) {
            return;
        }
        try {
            buffer.rewind();
            entry.ipv6Channel.send(buffer, new InetSocketAddress(ipv6Group, port));
        } catch (IOException | RuntimeException exception) {
            if (failingInterfaces.add(entry.descriptor.name() + " (IPv6)")) {
                logger.debug("IPv6 multicast failed on interface '" + entry.descriptor.name() + "': "
                        + exception.getMessage());
            }
        }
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

    private static DatagramChannel openChannel(
            NetworkInterfaceDescriptor descriptor,
            int ttl,
            InetAddress group
    ) throws IOException {
        NetworkInterface networkInterface = NetworkInterface.getByName(descriptor.name());
        if (networkInterface == null) {
            throw new IOException("OS network interface no longer exists: " + descriptor.name());
        }

        DatagramChannel channel = null;
        try {
            channel = DatagramChannel.open(
                    group instanceof Inet6Address ? StandardProtocolFamily.INET6 : StandardProtocolFamily.INET
            );
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
            channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, ttl);
            channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, networkInterface);
            // Sender sockets do not join the multicast group; binding to wildcard ephemeral port
            // keeps outgoing announcements resilient across DHCP or VPN address renewals. The wildcard must
            // match the group's family: NeoForge runs with -Djava.net.preferIPv6Addresses=system, which turns
            // the default wildcard into an IPv6 address that IPv4 channels reject.
            channel.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[group.getAddress().length]), 0));
            return channel;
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
            for (DatagramChannel channel : entry.openedChannels()) {
                try {
                    channel.close();
                } catch (IOException exception) {
                    if (firstError == null) {
                        firstError = exception;
                    } else {
                        firstError.addSuppressed(exception);
                    }
                }
            }
        }
        if (firstError != null) {
            throw firstError;
        }
    }

    /**
     * @param ipv6Channel {@code null} when the interface has no IPv6 or no IPv6 group is used
     */
    private record InterfaceChannel(
            NetworkInterfaceDescriptor descriptor,
            DatagramChannel channel,
            DatagramChannel ipv6Channel
    ) {
        private List<DatagramChannel> openedChannels() {
            return ipv6Channel == null ? List.of(channel) : List.of(channel, ipv6Channel);
        }
    }

    private record TransportState(InetSocketAddress destination, List<InterfaceChannel> channels) {
        private static final TransportState EMPTY = new TransportState(null, List.of());
    }
}
