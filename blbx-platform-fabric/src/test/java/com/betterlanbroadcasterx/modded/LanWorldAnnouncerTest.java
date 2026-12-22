package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanWorldAnnouncerTest {

    private static final NetworkInterfaceDescriptor ETHERNET = adapter("eth0", "Ethernet", "192.168.0.2");
    private static final NetworkInterfaceDescriptor VPN = adapter("tun0", "Friends VPN", "26.0.0.2");

    @TempDir
    private Path directory;
    private Path configFile;

    private final Object pinger = new Object();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final FakeNetwork network = new FakeNetwork();
    private List<NetworkInterfaceDescriptor> adapters = List.of(ETHERNET);
    private LanWorldAnnouncer announcer;

    @BeforeEach
    void createAnnouncer() {
        configFile = directory.resolve("lan-world.yml");
        announcer = new LanWorldAnnouncer(
                configFile,
                new CorePlaceholderResolver("26.1.2", "Fabric"),
                scheduler,
                () -> adapters,
                group -> {
                    network.ipv6Group = group;
                    return network;
                },
                BlbxLogger.noop()
        );
    }

    @Test
    void announcesLikeMinecraftUntilConfigured() {
        assertTrue(openWorld());
        assertEquals(List.of("[MOTD]Steve - My World[/MOTD][AD]25565[/AD]"), network.nextPackets());
        assertEquals(List.of(ETHERNET), network.adapters);
        assertNull(network.ipv6Group);
        assertTrue(Files.exists(configFile));
    }

    @Test
    void stopsWithTheWorldAndAnnouncesTheNextOne() {
        openWorld();

        announcer.stop(new Object());
        assertEquals(1, network.nextPackets().size());

        announcer.stop(pinger);
        assertEquals(List.of(), network.nextPackets());
        assertEquals(List.of(), network.adapters);

        assertTrue(openWorld());
        assertEquals(1, network.nextPackets().size());
    }

    @Test
    void neverStartsAfterTheWorldClosed() {
        assertTrue(announcer.takesOver(pinger, () -> false, this::world));
        assertEquals(List.of(), network.nextPackets());
    }

    @Test
    void leavesOtherAnnouncementsAlone() {
        openWorld();
        assertFalse(announcer.takesOver(new Object(), () -> true, this::world));
    }

    @Test
    void staysSilentWhenDisabled() throws IOException {
        Files.writeString(configFile, "broadcast-enabled: false\n");
        assertTrue(openWorld());
        assertEquals(List.of(), network.nextPackets());
    }

    @Test
    void leavesTheWorldToMinecraftWhenTheFileIsBroken() throws IOException {
        Files.writeString(configFile, "motd: \"never closed\n");
        assertFalse(openWorld());
        assertFalse(openWorld());
        assertEquals(List.of(), network.nextPackets());
        assertThrows(CompletionException.class, () -> announcer.readOptions().join());
        assertThrows(CompletionException.class, () -> announcer.save(LanWorldAnnouncer.DEFAULTS).join());
        assertEquals("motd: \"never closed\n", Files.readString(configFile));

        Files.writeString(configFile, "ttl: 9999\n");
        assertThrows(CompletionException.class, () -> announcer.readOptions().join());

        Files.writeString(configFile, "ttl: 1\n");
        announcer.save(announcer.readOptions().join().config()).join();
        assertTrue(openWorld());
        assertEquals(1, network.nextPackets().size());
    }

    @Test
    void leavesTheWorldToMinecraftWhenItCannotBeRead() {
        assertFalse(announcer.takesOver(pinger, () -> true, () -> {
            throw new NoSuchMethodError("changed in this Minecraft version");
        }));
        announcer.save(LanWorldAnnouncer.DEFAULTS).join();
        assertFalse(openWorld());
        announcer.stop(pinger);
        assertTrue(openWorld());
    }

    @Test
    void leavesTheWorldToMinecraftUntilANetworkIsAvailable() {
        adapters = List.of();
        assertFalse(openWorld());

        adapters = List.of(ETHERNET);
        assertEquals(1, network.nextPackets().size());
        assertTrue(openWorld());
    }

    @Test
    void waitsForTheChosenAdapter() throws IOException {
        Files.writeString(configFile, "network-interface: Friends VPN\n");
        assertTrue(openWorld());
        assertEquals(List.of(), network.nextPackets());

        adapters = List.of(ETHERNET, VPN);
        assertEquals(1, network.nextPackets().size());
        assertEquals(List.of(VPN), network.adapters);
    }

    @Test
    void appliesChangesToTheOpenWorld() {
        adapters = List.of(ETHERNET, VPN);
        openWorld();
        BroadcastConfig config = announcer.readOptions().join().config();

        announcer.save(config.toBuilder().motd("&a{world}").networkInterface("Friends VPN").build()).join();
        assertEquals(List.of("[MOTD]§aMy World[/MOTD][AD]25565[/AD]"), network.nextPackets());
        assertEquals(List.of(VPN), network.adapters);

        announcer.save(config.toBuilder().broadcastEnabled(false).build()).join();
        assertEquals(List.of(), network.nextPackets());
        assertTrue(openWorld());

        announcer.save(config).join();
        assertEquals(List.of("[MOTD]Steve - My World[/MOTD][AD]25565[/AD]"), network.nextPackets());
    }

    @Test
    void alsoAnnouncesToTheIpv6GroupOfTheGame() throws IOException {
        Inet6Address group = (Inet6Address) InetAddress.getByName("ff75:230::60");
        announcer.takesOver(pinger, () -> true, () -> new LanWorld("Steve", "My World", 25565, group, this::players));
        assertEquals(group, network.ipv6Group);
    }

    @Test
    void offersOnlyUsableAdapters() {
        NetworkInterfaceDescriptor unplugged =
                new NetworkInterfaceDescriptor("eth1", "Unplugged", List.of(), false, false, true, false, false);
        adapters = List.of(unplugged, ETHERNET, VPN);

        LanWorldAnnouncer.Options options = announcer.readOptions().join();

        assertEquals(List.of(ETHERNET, VPN), options.adapters());
        assertEquals(LanWorldAnnouncer.DEFAULTS, options.config());
    }

    @Test
    void savesOnlyLanWorldOptions() throws IOException {
        announcer.save(announcer.readOptions().join().config()).join();
        List<String> options = Files.readAllLines(configFile).stream()
                .filter(line -> line.matches("[a-z-]+:.*"))
                .map(line -> line.substring(0, line.indexOf(':')))
                .toList();
        assertEquals(List.of(
                "broadcast-enabled", "motd", "network-interface", "network-interface-exclude", "broadcast-delay-ms",
                "debug", "multicast-address", "multicast-port", "ttl"
        ), options);
    }

    private boolean openWorld() {
        return announcer.takesOver(pinger, () -> true, this::world);
    }

    private LanWorld world() {
        return new LanWorld("Steve", "My World", 25565, null, this::players);
    }

    private PlaceholderContext players() {
        return new PlaceholderContext(1, 8);
    }

    private static NetworkInterfaceDescriptor adapter(String name, String displayName, String address) {
        return new NetworkInterfaceDescriptor(name, displayName, List.of(address), true, false, true, false, false);
    }

    private final class FakeNetwork implements MulticastTransport {

        private final List<String> packets = new ArrayList<>();
        private List<NetworkInterfaceDescriptor> adapters = List.of();
        private Inet6Address ipv6Group;

        private List<String> nextPackets() {
            packets.clear();
            scheduler.runPeriodicTasks();
            return List.copyOf(packets);
        }

        @Override
        public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) {
            adapters = interfaces;
        }

        @Override
        public SendResult sendAll(byte[] payload) {
            packets.add(new String(payload, StandardCharsets.UTF_8));
            return new SendResult(adapters.size(), 0);
        }

        @Override
        public List<NetworkInterfaceDescriptor> activeInterfaces() {
            return adapters;
        }

        @Override
        public void close() {
            adapters = List.of();
        }
    }

    /**
     * Runs tasks at once on the calling thread. Periodic ones only run when the test asks for it.
     */
    private static final class ManualScheduler implements BlbxScheduler {

        private final List<Runnable> periodicTasks = new ArrayList<>();

        /**
         * Also runs what those tasks schedule, because a successful start retry schedules the announcement.
         */
        private void runPeriodicTasks() {
            List<Runnable> done = new ArrayList<>();
            while (!done.containsAll(periodicTasks)) {
                Runnable next = periodicTasks.stream().filter(task -> !done.contains(task)).findFirst().orElseThrow();
                done.add(next);
                next.run();
            }
        }

        @Override
        public void runAsync(Runnable task) {
            task.run();
        }

        @Override
        public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            periodicTasks.add(task);
            return new ScheduledTaskHandle() {
                @Override
                public void cancel() {
                    periodicTasks.remove(task);
                }

                @Override
                public boolean isCancelled() {
                    return !periodicTasks.contains(task);
                }
            };
        }

        @Override
        public void close() {
            periodicTasks.clear();
        }
    }
}
