package com.betterlanbroadcasterx.core.runtime;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanBroadcastPacket;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanBroadcastEngineTest {

    private static final NetworkInterfaceDescriptor ETH0 = new NetworkInterfaceDescriptor(
            "eth0", "Ethernet Adapter", List.of("192.168.1.10"), true, false, true, false, false
    );
    private static final NetworkInterfaceDescriptor VPN0 = new NetworkInterfaceDescriptor(
            "vpn0", "Radmin VPN", List.of("26.10.20.30"), true, false, true, true, true
    );
    private static final NetworkInterfaceDescriptor DOCKER0 = new NetworkInterfaceDescriptor(
            "docker0", "Docker Bridge", List.of("172.17.0.1"), true, false, true, true, false
    );

    @Test
    @DisplayName("Starts, selects interfaces with exclusions, encodes compatible LAN payload, and caches unchanged payloads")
    void startsBroadcastsAndCachesPayload() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicReference<PlaceholderContext> contextRef = new AtomicReference<>(new PlaceholderContext(3, 20));
        ServerStatusProvider statusProvider = new ServerStatusProvider() {
            @Override
            public PlaceholderContext placeholderContext() {
                return contextRef.get();
            }

            @Override
            public int detectedServerPort() {
                return 25565;
            }
        };

        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0, VPN0, DOCKER0),
                transport,
                statusProvider,
                scheduler,
                new AtomicLong(0L),
                new AtomicLong(1_700_000_000_000L)
        );

        BroadcastConfig config = BroadcastConfig.builder()
                .broadcastEnabled(true)
                .motd("BLBX Server [{online}/{max}]")
                .networkInterface("auto")
                .networkInterfaceExcludes(List.of("docker0"))
                .build();

        engine.start(config).join();

        assertEquals(BroadcasterState.RUNNING, engine.state());
        assertEquals(List.of(ETH0, VPN0), transport.activeInterfaces());
        assertEquals(1, transport.openCalls.get());
        assertEquals(Duration.ofMillis(1500), scheduler.lastPeriod);

        engine.executeBroadcastCycle();
        engine.executeBroadcastCycle();

        assertEquals(2, transport.sentPayloads.size());
        String firstWire = new String(transport.sentPayloads.get(0), StandardCharsets.UTF_8);
        assertEquals("[MOTD]BLBX Server [3/20][/MOTD][AD]25565[/AD]", firstWire);
        assertEquals(new LanBroadcastPacket("BLBX Server [3/20]", 25565), new LanPacketCodec().decode(transport.sentPayloads.get(0)));
        // Exact same cached byte array reused on unchanged state.
        assertTrue(transport.sentPayloads.get(0) == transport.sentPayloads.get(1));

        // Changing player count invalidates cache and updates payload.
        contextRef.set(new PlaceholderContext(4, 20));
        engine.executeBroadcastCycle();
        assertEquals("[MOTD]BLBX Server [4/20][/MOTD][AD]25565[/AD]",
                new String(transport.sentPayloads.get(2), StandardCharsets.UTF_8));

        BroadcasterStatus status = engine.status();
        assertEquals(BroadcasterState.RUNNING, status.state());
        assertEquals(25565, status.advertisedPort());
        assertEquals(3L, status.cycles());
        assertEquals(6L, status.packetsSent());
        assertEquals(0L, status.packetsFailed());
        assertEquals(1_700_000_000_000L, status.lastSuccessEpochMillis());

        engine.stop().join();
        assertEquals(BroadcasterState.STOPPED, engine.state());
        assertTrue(scheduler.lastHandle.isCancelled());
        assertEquals(1, transport.closeCalls.get());
    }

    @Test
    @DisplayName("Reconfigure preserves channels when only MOTD/port change and reopens channels when network settings change")
    void reconfigureBehaviorAndFailurePreservation() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0, VPN0),
                transport,
                fixedStatus(25565),
                scheduler,
                new AtomicLong(0L),
                new AtomicLong(1_000L)
        );

        BroadcastConfig initial = BroadcastConfig.builder()
                .motd("Initial")
                .serverPort(25565)
                .broadcastIntervalMs(1500)
                .build();
        engine.start(initial).join();
        assertEquals(1, transport.openCalls.get());

        // Non-network change: MOTD and port only -> no transport reopen, no task reschedule.
        ScheduledTaskHandle firstTask = scheduler.lastHandle;
        engine.reconfigure(initial.toBuilder().motd("Updated").serverPort(25566).build()).join();
        assertEquals(1, transport.openCalls.get());
        assertFalse(firstTask.isCancelled());
        assertEquals(25566, engine.status().advertisedPort());

        // Interval change -> reschedules task without reopening sockets.
        engine.reconfigure(initial.toBuilder().motd("Updated").serverPort(25566).broadcastIntervalMs(2500).build()).join();
        assertEquals(1, transport.openCalls.get());
        assertTrue(firstTask.isCancelled());
        assertEquals(Duration.ofMillis(2500), scheduler.lastPeriod);

        // Network change -> reopens transport with manual interface.
        engine.reconfigure(initial.toBuilder().networkInterface("Radmin VPN").build()).join();
        assertEquals(2, transport.openCalls.get());
        assertEquals(List.of(VPN0), transport.activeInterfaces());

        // Failing reconfigure (non-existent interface) preserves active RUNNING state and channels.
        assertThrows(CompletionException.class,
                () -> engine.reconfigure(initial.toBuilder().networkInterface("missing0").build()).join());
        assertEquals(BroadcasterState.RUNNING, engine.state());
        assertEquals(List.of(VPN0), transport.activeInterfaces());
    }

    @Test
    @DisplayName("Throttles recovery attempts after send failures and recovers once throttle window elapses")
    void throttledFailureRecovery() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicLong nanoClock = new AtomicLong(1_000_000_000L);
        AtomicReference<List<NetworkInterfaceDescriptor>> hostNics = new AtomicReference<>(List.of(ETH0));

        LanBroadcastEngine engine = createEngine(
                hostNics::get,
                transport,
                fixedStatus(25565),
                scheduler,
                nanoClock,
                new AtomicLong(5_000L)
        );

        engine.start(BroadcastConfig.defaults()).join();
        assertEquals(1, transport.openCalls.get());

        // Simulate send failure while interface switches from ETH0 to VPN0.
        transport.failNextSend.set(true);
        hostNics.set(List.of(VPN0));
        engine.executeBroadcastCycle();

        // First failure triggers immediate recovery attempt.
        assertEquals(2, transport.openCalls.get());
        assertEquals(List.of(VPN0), transport.activeInterfaces());
        assertEquals(1L, engine.status().packetsFailed());

        // Second failure within the 5-second throttle window must NOT reopen transport again.
        nanoClock.addAndGet(TimeUnit.SECONDS.toNanos(2));
        transport.failNextSend.set(true);
        engine.executeBroadcastCycle();
        assertEquals(2, transport.openCalls.get());

        // After throttle window passes (total 6s > 5s), recovery runs again.
        nanoClock.addAndGet(TimeUnit.SECONDS.toNanos(4));
        transport.failNextSend.set(true);
        hostNics.set(List.of(ETH0, VPN0));
        engine.executeBroadcastCycle();
        assertEquals(3, transport.openCalls.get());
        assertEquals(List.of(ETH0, VPN0), transport.activeInterfaces());
    }

    @Test
    @DisplayName("Failed startup enters FAILED state, allows retry, and shutdown permanently releases resources")
    void failureRetryAndTerminalShutdownCleanup() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicBoolean failOpen = new AtomicBoolean(true);
        transport.failOpenFlag = failOpen;

        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0),
                transport,
                fixedStatus(25565),
                scheduler,
                new AtomicLong(0L),
                new AtomicLong(1_000L)
        );

        assertThrows(CompletionException.class, () -> engine.start(BroadcastConfig.defaults()).join());
        assertEquals(BroadcasterState.FAILED, engine.state());
        assertNotNull(engine.status().lastError());

        // Retry start succeeds after transient error clears.
        failOpen.set(false);
        engine.start(BroadcastConfig.defaults()).join();
        assertEquals(BroadcasterState.RUNNING, engine.state());

        // Terminal shutdown closes transport, cancels task, and is idempotent.
        engine.shutdown().join();
        assertEquals(BroadcasterState.SHUTDOWN, engine.state());
        assertTrue(scheduler.lastHandle.isCancelled());
        assertEquals(1, transport.closeCalls.get());

        engine.shutdown().join();
        assertEquals(BroadcasterState.SHUTDOWN, engine.state());

        assertThrows(CompletionException.class, () -> engine.start(BroadcastConfig.defaults()).join());
        assertThrows(CompletionException.class, () -> engine.reconfigure(BroadcastConfig.defaults()).join());
    }

    @Test
    @DisplayName("status() and state() remain non-blocking while network sendAll() is in flight on DefaultBlbxScheduler")
    void statusDoesNotBlockDuringNetworkIo() throws Exception {
        CountDownLatch enteredSend = new CountDownLatch(1);
        CountDownLatch releaseSend = new CountDownLatch(1);

        FakeTransport blockingTransport = new FakeTransport() {
            @Override
            public SendResult sendAll(byte[] payload, boolean ipv6) throws IOException {
                enteredSend.countDown();
                try {
                    if (!releaseSend.await(5, TimeUnit.SECONDS)) {
                        throw new IOException("Timed out waiting to release test send.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted during test send.", exception);
                }
                return super.sendAll(payload, ipv6);
            }
        };

        LanBroadcastEngine engine = new LanBroadcastEngine(
                () -> List.of(ETH0),
                blockingTransport,
                fixedStatus(25565),
                BlbxLogger.noop()
        );

        try {
            engine.start(BroadcastConfig.builder().broadcastIntervalMs(50).build()).get(5, TimeUnit.SECONDS);
            assertTrue(enteredSend.await(5, TimeUnit.SECONDS), "Engine should invoke transport.sendAll");

            // Read status and state while sendAll is blocked -> must return immediately without deadlock/wait.
            BroadcasterStatus snapshot = engine.status();
            assertEquals(BroadcasterState.RUNNING, snapshot.state());
            assertEquals(BroadcasterState.RUNNING, engine.state());
        } finally {
            releaseSend.countDown();
            engine.shutdown().get(5, TimeUnit.SECONDS);
        }

        assertEquals(BroadcasterState.SHUTDOWN, engine.state());
        assertEquals(1, blockingTransport.closeCalls.get());
    }

    @Test
    @DisplayName("DefaultBlbxScheduler validates inputs and closes cleanly")
    void defaultSchedulerValidationAndClose() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultBlbxScheduler("  "));
        DefaultBlbxScheduler scheduler = new DefaultBlbxScheduler("BLBX-Test");
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> scheduler.scheduleAtFixedRate(() -> { }, Duration.ofMillis(-1), Duration.ofMillis(100)));
            assertThrows(IllegalArgumentException.class,
                    () -> scheduler.scheduleAtFixedRate(() -> { }, Duration.ZERO, Duration.ZERO));
        } finally {
            scheduler.close();
        }
    }

    @Test
    @DisplayName("Repeated start/stop cycles cancel prior tasks, close sockets, and reset recovery throttling")
    void repeatedStartStopCyclesReleaseResourcesCleanly() {
        List<ManualTaskHandle> createdHandles = new ArrayList<>();
        ManualScheduler scheduler = new ManualScheduler() {
            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                ScheduledTaskHandle handle = super.scheduleAtFixedRate(task, initialDelay, period);
                createdHandles.add((ManualTaskHandle) handle);
                return handle;
            }
        };
        FakeTransport transport = new FakeTransport();
        AtomicLong nanoClock = new AtomicLong(1_000_000_000L);
        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0),
                transport,
                fixedStatus(25565),
                scheduler,
                nanoClock,
                new AtomicLong(10_000L)
        );

        for (int i = 0; i < 3; i++) {
            engine.start(BroadcastConfig.defaults()).join();
            assertEquals(BroadcasterState.RUNNING, engine.state());
            engine.executeBroadcastCycle();
            engine.stop().join();
            assertEquals(BroadcasterState.STOPPED, engine.state());
            assertTrue(transport.activeInterfaces().isEmpty());
        }

        assertEquals(3, createdHandles.size());
        assertTrue(createdHandles.stream().allMatch(ManualTaskHandle::isCancelled));
        assertEquals(3, transport.openCalls.get());
        assertEquals(3, transport.closeCalls.get());
    }

    @Test
    @DisplayName("Failure after transport open during startup closes transport without leaking sockets")
    void startupFailureAfterTransportOpenClosesTransport() {
        BlbxScheduler failingScheduler = new BlbxScheduler() {
            @Override
            public void runAsync(Runnable task) {
                task.run();
            }

            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                throw new IllegalStateException("Simulated scheduler rejection");
            }

            @Override
            public void close() {
            }
        };
        FakeTransport transport = new FakeTransport();
        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0),
                transport,
                fixedStatus(25565),
                failingScheduler,
                new AtomicLong(0L),
                new AtomicLong(1_000L)
        );

        assertThrows(CompletionException.class, () -> engine.start(BroadcastConfig.defaults()).join());
        assertEquals(BroadcasterState.FAILED, engine.state());
        assertEquals(1, transport.openCalls.get());
        assertEquals(1, transport.closeCalls.get());
        assertTrue(transport.activeInterfaces().isEmpty());
    }

    @Test
    @DisplayName("Automatic startup keeps retrying until the network is ready")
    void startWithRetryRecoversWhenNetworkAppearsAfterBoot() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicReference<List<NetworkInterfaceDescriptor>> hostNics = new AtomicReference<>(List.of());
        LanBroadcastEngine engine = createEngine(
                hostNics::get, transport, fixedStatus(25565), scheduler, new AtomicLong(0L), new AtomicLong(1_000L)
        );

        engine.startWithRetry(BroadcastConfig.defaults()).join();
        assertEquals(BroadcasterState.FAILED, engine.state());
        assertEquals(LanBroadcastEngine.START_RETRY_INTERVAL, scheduler.lastPeriod);
        ManualTaskHandle retryHandle = scheduler.lastHandle;
        Runnable retry = scheduler.lastTask;

        retry.run();
        assertEquals(BroadcasterState.FAILED, engine.state());
        assertFalse(retryHandle.isCancelled());

        hostNics.set(List.of(ETH0));
        retry.run();
        assertEquals(BroadcasterState.RUNNING, engine.state());
        assertEquals(List.of(ETH0), transport.activeInterfaces());
        assertTrue(retryHandle.isCancelled());
    }

    @Test
    @DisplayName("Stopping cancels a pending automatic start retry")
    void stopCancelsPendingStartRetry() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicReference<List<NetworkInterfaceDescriptor>> hostNics = new AtomicReference<>(List.of());
        LanBroadcastEngine engine = createEngine(
                hostNics::get, transport, fixedStatus(25565), scheduler, new AtomicLong(0L), new AtomicLong(1_000L)
        );

        engine.startWithRetry(BroadcastConfig.defaults()).join();
        Runnable retry = scheduler.lastTask;
        engine.stop().join();
        assertTrue(scheduler.lastHandle.isCancelled());

        hostNics.set(List.of(ETH0));
        retry.run();
        assertEquals(BroadcasterState.STOPPED, engine.state());
        assertEquals(0, transport.openCalls.get());
    }

    @Test
    @DisplayName("Adapters that appear, change address, or return join a running broadcast")
    void refreshesInterfacesWhileRunning() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicLong nanoClock = new AtomicLong(0L);
        AtomicReference<List<NetworkInterfaceDescriptor>> hostNics = new AtomicReference<>(List.of(ETH0));
        LanBroadcastEngine engine = createEngine(
                hostNics::get, transport, fixedStatus(25565), scheduler, nanoClock, new AtomicLong(1_000L)
        );
        engine.start(BroadcastConfig.defaults()).join();

        // Nothing is enumerated again before the refresh interval elapses.
        hostNics.set(List.of(ETH0, VPN0));
        engine.executeBroadcastCycle();
        assertEquals(1, transport.openCalls.get());

        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(List.of(ETH0, VPN0), transport.activeInterfaces());
        assertEquals(List.of(ETH0, VPN0), engine.status().activeInterfaces());

        // Unchanged adapters never reopen sockets.
        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(2, transport.openCalls.get());

        // DHCP gives the same adapter another address.
        NetworkInterfaceDescriptor renewedEth0 = new NetworkInterfaceDescriptor(
                "eth0", "Ethernet Adapter", List.of("192.168.1.99"), true, false, true, false, false
        );
        hostNics.set(List.of(renewedEth0, VPN0));
        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(List.of(renewedEth0, VPN0), transport.activeInterfaces());

        // An adapter drops with a send failure and comes back later.
        hostNics.set(List.of(renewedEth0));
        transport.failNextSend.set(true);
        engine.executeBroadcastCycle();
        assertEquals(List.of(renewedEth0), transport.activeInterfaces());

        hostNics.set(List.of(renewedEth0, VPN0));
        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(List.of(renewedEth0, VPN0), transport.activeInterfaces());
    }

    @Test
    @DisplayName("Losing every adapter keeps the current channels and reopens them when the network returns")
    void refreshKeepsChannelsWhileNoAdapterIsEligible() {
        ManualScheduler scheduler = new ManualScheduler();
        FakeTransport transport = new FakeTransport();
        AtomicLong nanoClock = new AtomicLong(0L);
        AtomicReference<List<NetworkInterfaceDescriptor>> hostNics = new AtomicReference<>(List.of(ETH0));
        LanBroadcastEngine engine = createEngine(
                hostNics::get, transport, fixedStatus(25565), scheduler, nanoClock, new AtomicLong(1_000L)
        );
        engine.start(BroadcastConfig.defaults()).join();

        hostNics.set(List.of());
        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(BroadcasterState.RUNNING, engine.state());
        assertEquals(List.of(ETH0), transport.activeInterfaces());
        assertEquals(1, transport.openCalls.get());

        hostNics.set(List.of(ETH0));
        nanoClock.addAndGet(LanBroadcastEngine.INTERFACE_REFRESH_NANOS);
        engine.executeBroadcastCycle();
        assertEquals(2, transport.openCalls.get());
    }

    @Test
    @DisplayName("Sends nothing until a dynamic MOTD is known and never caches it")
    void waitsForDynamicMotdAndDoesNotCacheIt() {
        FakeTransport transport = new FakeTransport();
        AtomicReference<String> motd = new AtomicReference<>();
        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0), transport, fixedStatus(25565), new ManualScheduler(),
                new AtomicLong(0L), new AtomicLong(0L),
                new PlaceholderResolver() {
                    @Override
                    public String resolve(String template, PlaceholderContext context) {
                        return motd.get();
                    }

                    @Override
                    public boolean isDynamic(String template) {
                        return true;
                    }
                }
        );
        engine.start(BroadcastConfig.builder().broadcastEnabled(true).motd("%tps%").build()).join();

        engine.executeBroadcastCycle();
        assertEquals(0, transport.sentPayloads.size());
        assertEquals(0L, engine.status().packetsFailed());

        motd.set("20");
        engine.executeBroadcastCycle();
        motd.set("19");
        engine.executeBroadcastCycle();

        assertEquals("[MOTD]20[/MOTD][AD]25565[/AD]", new String(transport.sentPayloads.get(0), StandardCharsets.UTF_8));
        assertEquals("[MOTD]19[/MOTD][AD]25565[/AD]", new String(transport.sentPayloads.get(1), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Announces over IPv6 only while the server accepts it, and asks again on reload")
    void announcesOverIpv6OnlyWhileTheServerAcceptsIt() {
        FakeTransport transport = new FakeTransport();
        AtomicBoolean acceptsIpv6 = new AtomicBoolean(false);
        ServerStatusProvider statusProvider = new ServerStatusProvider() {
            @Override
            public PlaceholderContext placeholderContext() {
                return new PlaceholderContext(1, 10);
            }

            @Override
            public int detectedServerPort() {
                return 25565;
            }

            @Override
            public boolean acceptsIpv6() {
                return acceptsIpv6.get();
            }
        };
        LanBroadcastEngine engine = createEngine(
                () -> List.of(ETH0), transport, statusProvider, new ManualScheduler(), new AtomicLong(), new AtomicLong());

        engine.start(BroadcastConfig.defaults()).join();
        engine.executeBroadcastCycle();
        acceptsIpv6.set(true);
        engine.reconfigure(BroadcastConfig.defaults()).join();
        engine.executeBroadcastCycle();

        assertEquals(List.of(false, true), transport.sentOverIpv6);
    }

    private static LanBroadcastEngine createEngine(
            NetworkInterfaceProvider provider,
            MulticastTransport transport,
            ServerStatusProvider statusProvider,
            BlbxScheduler scheduler,
            AtomicLong nanoClock,
            AtomicLong epochClock
    ) {
        return createEngine(provider, transport, statusProvider, scheduler, nanoClock, epochClock,
                new CorePlaceholderResolver());
    }

    private static LanBroadcastEngine createEngine(
            NetworkInterfaceProvider provider,
            MulticastTransport transport,
            ServerStatusProvider statusProvider,
            BlbxScheduler scheduler,
            AtomicLong nanoClock,
            AtomicLong epochClock,
            PlaceholderResolver placeholderResolver
    ) {
        return new LanBroadcastEngine(
                new LanPacketCodec(),
                provider,
                new NetworkInterfaceSelector(),
                transport,
                statusProvider,
                placeholderResolver,
                scheduler,
                false,
                BlbxLogger.noop(),
                nanoClock::get,
                epochClock::get,
                TimeUnit.SECONDS.toNanos(5),
                TimeUnit.SECONDS.toNanos(10),
                TimeUnit.SECONDS.toNanos(5)
        );
    }

    private static ServerStatusProvider fixedStatus(int port) {
        return new ServerStatusProvider() {
            @Override
            public PlaceholderContext placeholderContext() {
                return new PlaceholderContext(1, 10);
            }

            @Override
            public int detectedServerPort() {
                return port;
            }
        };
    }

    private static class ManualScheduler implements BlbxScheduler {
        Duration lastPeriod;
        ManualTaskHandle lastHandle;
        Runnable lastTask;

        @Override
        public void runAsync(Runnable task) {
            task.run();
        }

        @Override
        public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            this.lastPeriod = period;
            this.lastTask = task;
            this.lastHandle = new ManualTaskHandle();
            return this.lastHandle;
        }

        @Override
        public void close() {
        }
    }

    private static final class ManualTaskHandle implements ScheduledTaskHandle {
        private boolean cancelled;

        @Override
        public void cancel() {
            this.cancelled = true;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }
    }

    private static class FakeTransport implements MulticastTransport {
        final AtomicInteger openCalls = new AtomicInteger();
        final AtomicInteger closeCalls = new AtomicInteger();
        final AtomicBoolean failNextSend = new AtomicBoolean(false);
        final List<byte[]> sentPayloads = new CopyOnWriteArrayList<>();
        final List<Boolean> sentOverIpv6 = new CopyOnWriteArrayList<>();
        AtomicBoolean failOpenFlag = new AtomicBoolean(false);
        private volatile List<NetworkInterfaceDescriptor> active = List.of();

        @Override
        public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) throws IOException {
            openCalls.incrementAndGet();
            if (failOpenFlag.get()) {
                throw new IOException("Simulated open failure");
            }
            active = List.copyOf(new ArrayList<>(interfaces));
        }

        @Override
        public SendResult sendAll(byte[] payload, boolean ipv6) throws IOException {
            if (failNextSend.getAndSet(false)) {
                return new SendResult(0, Math.max(1, active.size()));
            }
            sentPayloads.add(payload);
            sentOverIpv6.add(ipv6);
            return new SendResult(active.size(), 0);
        }

        @Override
        public List<NetworkInterfaceDescriptor> activeInterfaces() {
            return active;
        }

        @Override
        public void close() throws IOException {
            closeCalls.incrementAndGet();
            active = List.of();
        }
    }
}
