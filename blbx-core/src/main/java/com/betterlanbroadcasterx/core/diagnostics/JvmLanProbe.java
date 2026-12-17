package com.betterlanbroadcasterx.core.diagnostics;

import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.protocol.ProtocolException;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * {@link LanProbe} built on non-blocking Java NIO, so every wait has a time limit and can be cancelled.
 */
public final class JvmLanProbe implements LanProbe {

    private static final long CANCEL_CHECK_MILLIS = 250L;

    private final BlbxLogger logger;
    private final BooleanSupplier cancelled;
    private final LanPacketCodec codec = new LanPacketCodec();

    /**
     * @param cancelled checked several times per second; once {@code true}, waits end early
     */
    public JvmLanProbe(BlbxLogger logger, BooleanSupplier cancelled) {
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.cancelled = Objects.requireNonNull(cancelled, "cancelled must not be null");
    }

    @Override
    public Capture listen(
            List<NetworkInterfaceDescriptor> interfaces,
            int advertisedPort,
            Duration duration
    ) throws IOException {
        long deadline = System.nanoTime() + duration.toNanos();
        try (Selector selector = Selector.open();
             DatagramChannel channel = DatagramChannel.open(StandardProtocolFamily.INET)) {
            // Shares the port with a Minecraft client that may be open on this computer.
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
            // The wildcard must be explicitly IPv4: see NioDatagramMulticastTransport.
            channel.bind(new InetSocketAddress(
                    InetAddress.getByAddress(new byte[4]),
                    LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT
            ));
            Set<String> joined = joinGroup(channel, interfaces);
            if (joined.isEmpty()) {
                throw new IOException("No network interface could be listened on.");
            }
            channel.configureBlocking(false);
            channel.register(selector, SelectionKey.OP_READ);

            Set<InetSocketAddress> senders = new HashSet<>();
            ByteBuffer buffer = ByteBuffer.allocate(LanDiscoveryProtocol.DEFAULT_MAX_PACKET_BYTES);
            while (await(selector, deadline)) {
                selector.selectedKeys().clear();
                InetSocketAddress sender;
                while ((sender = (InetSocketAddress) channel.receive(buffer.clear())) != null) {
                    if (announces(buffer.flip(), advertisedPort)) {
                        senders.add(sender);
                    }
                }
            }
            return new Capture(joined, senders);
        }
    }

    @Override
    public Set<String> reachableHosts(Collection<String> hosts, int port, Duration timeout) throws IOException {
        long deadline = System.nanoTime() + timeout.toNanos();
        Set<String> reachable = new HashSet<>();
        List<SocketChannel> channels = new ArrayList<>();
        try (Selector selector = Selector.open()) {
            for (String host : hosts) {
                SocketChannel channel = SocketChannel.open(StandardProtocolFamily.INET);
                channels.add(channel);
                channel.configureBlocking(false);
                channel.register(selector, SelectionKey.OP_CONNECT, host);
                try {
                    if (channel.connect(new InetSocketAddress(host, port))) {
                        reachable.add(host);
                        channel.close();
                    }
                } catch (IOException refused) {
                    channel.close();
                }
            }
            while (channels.stream().anyMatch(SocketChannel::isOpen) && await(selector, deadline)) {
                for (SelectionKey key : selector.selectedKeys()) {
                    try (SocketChannel channel = (SocketChannel) key.channel()) {
                        if (channel.finishConnect()) {
                            reachable.add((String) key.attachment());
                        }
                    } catch (IOException refused) {
                        // A refused connection is the answer, not a failure of the check.
                    }
                }
                selector.selectedKeys().clear();
            }
            return reachable;
        } finally {
            for (SocketChannel channel : channels) {
                channel.close();
            }
        }
    }

    /**
     * Waits for network activity. Returns {@code false} once the time is over or the check was cancelled.
     */
    private boolean await(Selector selector, long deadline) throws IOException {
        long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (remaining <= 0 || cancelled.getAsBoolean()) {
            return false;
        }
        selector.select(Math.min(remaining, CANCEL_CHECK_MILLIS));
        return true;
    }

    private Set<String> joinGroup(DatagramChannel channel, List<NetworkInterfaceDescriptor> interfaces)
            throws IOException {
        InetAddress group = InetAddress.getByName(LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS);
        Set<String> joined = new HashSet<>();
        for (NetworkInterfaceDescriptor descriptor : interfaces) {
            try {
                NetworkInterface networkInterface = NetworkInterface.getByName(descriptor.name());
                if (networkInterface != null) {
                    channel.join(group, networkInterface);
                    joined.add(descriptor.name());
                }
            } catch (IOException | RuntimeException exception) {
                logger.debug("Could not listen on interface '" + descriptor.name() + "': " + exception.getMessage());
            }
        }
        return joined;
    }

    private boolean announces(ByteBuffer datagram, int port) {
        byte[] payload = new byte[datagram.remaining()];
        datagram.get(payload);
        try {
            return codec.decode(payload).port() == port;
        } catch (ProtocolException notAnAnnouncement) {
            return false;
        }
    }
}
