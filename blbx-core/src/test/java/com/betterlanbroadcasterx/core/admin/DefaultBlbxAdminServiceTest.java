package com.betterlanbroadcasterx.core.admin;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.diagnostics.DoctorReport;
import com.betterlanbroadcasterx.core.diagnostics.LanProbe;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultBlbxAdminServiceTest {

    private static final NetworkInterfaceDescriptor ETH0 = new NetworkInterfaceDescriptor(
            "eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false
    );
    private static final NetworkInterfaceDescriptor DOCKER0 = new NetworkInterfaceDescriptor(
            "docker0", "Docker Bridge", List.of("172.17.0.1"), true, false, true, true, false
    );

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Start and stop persist broadcast-enabled safely and prevent duplicate transitions")
    void startAndStopPersistEnabledFlag() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.defaults());

        AdminOperationResult<BroadcasterStatus> started = fixture.admin.startBroadcasting().join();
        assertTrue(started.success());
        assertEquals("command.start.success", started.messageKey());
        assertEquals(BroadcasterState.RUNNING, fixture.engine.state());
        assertTrue(fixture.admin.currentConfig().broadcastEnabled());
        assertTrue(fixture.configStore.reload().broadcastEnabled());

        // Duplicate start is rejected safely.
        AdminOperationResult<BroadcasterStatus> dupStart = fixture.admin.startBroadcasting().join();
        assertFalse(dupStart.success());
        assertEquals("command.start.already_running", dupStart.messageKey());

        AdminOperationResult<BroadcasterStatus> stopped = fixture.admin.stopBroadcasting().join();
        assertTrue(stopped.success());
        assertEquals("command.stop.success", stopped.messageKey());
        assertEquals(BroadcasterState.STOPPED, fixture.engine.state());
        assertFalse(fixture.admin.currentConfig().broadcastEnabled());
        assertFalse(fixture.configStore.reload().broadcastEnabled());

        // Duplicate stop is rejected safely.
        AdminOperationResult<BroadcasterStatus> dupStop = fixture.admin.stopBroadcasting().join();
        assertFalse(dupStop.success());
        assertEquals("command.stop.already_stopped", dupStop.messageKey());
    }

    @Test
    @DisplayName("Valid configuration updates persist cleanly and invalid updates cause zero partial application")
    void validatesConfigUpdatesWithoutPartialApplication() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.defaults());
        fixture.admin.startBroadcasting().join();

        AdminOperationResult<BroadcastConfig> updated = fixture.admin.updateConfig(
                "motd",
                builder -> builder.motd("Updated MOTD [{online}/{max}]")
        ).join();
        assertTrue(updated.success());
        assertEquals("Updated MOTD [{online}/{max}]", fixture.configStore.reload().motd());

        // Invalid interval rejected without touching current config or disk.
        AdminOperationResult<BroadcastConfig> badInterval = fixture.admin.updateConfig(
                "broadcast-delay-ms",
                builder -> builder.broadcastIntervalMs(10L)
        ).join();
        assertFalse(badInterval.success());
        assertEquals("config.invalid_value", badInterval.messageKey());
        assertEquals(1500L, fixture.admin.currentConfig().broadcastIntervalMs());
        assertEquals(1500L, fixture.configStore.reload().broadcastIntervalMs());

        // Runtime-failing network interface rejected without persisting invalid selector.
        AdminOperationResult<BroadcastConfig> badNic = fixture.admin.selectInterface("missing99").join();
        assertFalse(badNic.success());
        assertEquals("auto", fixture.admin.currentConfig().networkInterface());
        assertEquals("auto", fixture.configStore.reload().networkInterface());

        // Unsupported locale rejected cleanly.
        AdminOperationResult<BroadcastConfig> badLocale = fixture.admin.selectLanguage("xx-ZZ").join();
        assertFalse(badLocale.success());
        assertEquals("config.unsupported_locale", badLocale.messageKey());

        // Valid locale change updates TranslationService without stopping active broadcast.
        AdminOperationResult<BroadcastConfig> goodLocale = fixture.admin.selectLanguage("en-US").join();
        assertTrue(goodLocale.success());
        assertEquals(SupportedLocale.EN_US, fixture.admin.activeLocale());
        assertEquals(BroadcasterState.RUNNING, fixture.engine.state());
    }

    @Test
    @DisplayName("Reload applies valid disk changes and aborts cleanly on malformed YAML without corrupting files")
    void reloadHandlesValidAndMalformedYamlSafely() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.defaults());
        fixture.admin.startBroadcasting().join();

        // Update file on disk to new MOTD and language.
        BroadcastConfig externalEdit = fixture.admin.currentConfig().toBuilder()
                .motd("Reloaded Server")
                .language("fr-FR")
                .build();
        fixture.configStore.save(externalEdit);

        AdminOperationResult<AdminDiagnostics> reloadOk = fixture.admin.reloadAll().join();
        assertTrue(reloadOk.success());
        assertEquals("Reloaded Server", fixture.admin.currentConfig().motd());
        assertEquals(SupportedLocale.FR_FR, fixture.admin.activeLocale());
        assertEquals(BroadcasterState.RUNNING, fixture.engine.state());

        // Corrupt file on disk -> reload must fail and leave active state & corrupted file intact.
        String broken = "motd: [broken\n";
        Files.writeString(fixture.configFile, broken, StandardCharsets.UTF_8);

        AdminOperationResult<AdminDiagnostics> reloadFail = fixture.admin.reloadAll().join();
        assertFalse(reloadFail.success());
        assertEquals("command.reload.failed", reloadFail.messageKey());
        assertEquals("Reloaded Server", fixture.admin.currentConfig().motd());
        assertEquals(broken, Files.readString(fixture.configFile, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Inspects interfaces classifying selected, excluded, and selection errors")
    void inspectsInterfacesAndExclusions() throws IOException {
        Fixture fixture = createFixture(
                BroadcastConfig.builder().networkInterfaceExcludes(List.of("docker0")).build()
        );

        AdminOperationResult<InterfaceDiagnostics> result = fixture.admin.inspectInterfaces().join();
        assertTrue(result.success());
        InterfaceDiagnostics diag = result.value();
        assertEquals(List.of(ETH0, DOCKER0), diag.discovered());
        assertEquals(List.of(ETH0), diag.selected());
        assertEquals(List.of(DOCKER0), diag.excluded());
        assertFalse(diag.hasSelectionError());

        // Adding eth0 to exclusions produces a clear selectionError without throwing.
        fixture.admin.addInterfaceExclusion("eth0").join();
        InterfaceDiagnostics afterExclude = fixture.admin.inspectInterfaces().join().value();
        assertTrue(afterExclude.hasSelectionError());
        assertEquals(List.of(ETH0, DOCKER0), afterExclude.excluded());

        // Removing eth0 exclusion restores selection.
        fixture.admin.removeInterfaceExclusion("eth0").join();
        InterfaceDiagnostics restored = fixture.admin.inspectInterfaces().join().value();
        assertFalse(restored.hasSelectionError());
        assertEquals(List.of(ETH0), restored.selected());
    }

    @Test
    @DisplayName("Concurrent configuration updates are serialized without lost updates")
    void concurrentConfigMutationsPreserveAllChanges() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.defaults());

        var f1 = fixture.admin.updateConfig("motd", b -> b.motd("Serialized MOTD"));
        var f2 = fixture.admin.updateConfig("broadcast-delay-ms", b -> b.broadcastIntervalMs(2500L));
        var f3 = fixture.admin.selectLanguage("es-ES");

        assertTrue(f1.join().success());
        assertTrue(f2.join().success());
        assertTrue(f3.join().success());

        BroadcastConfig persisted = fixture.configStore.reload();
        assertEquals("Serialized MOTD", persisted.motd());
        assertEquals(2500L, persisted.broadcastIntervalMs());
        assertEquals("es-es", persisted.language());
        assertEquals(SupportedLocale.ES_ES, fixture.admin.activeLocale());
    }

    @Test
    @DisplayName("Settings can be changed while an enabled broadcast is waiting for the network")
    void savesSettingsWhileBroadcastIsDown() throws IOException {
        Fixture fixture = createFixture(
                BroadcastConfig.builder().networkInterfaceExcludes(List.of("eth0", "docker0")).build()
        );
        fixture.engine.startWithRetry(fixture.admin.currentConfig()).join();
        assertEquals(BroadcasterState.FAILED, fixture.engine.state());

        assertTrue(fixture.admin.updateConfig("motd", b -> b.motd("Offline edit")).join().success());
        assertEquals("Offline edit", fixture.configStore.reload().motd());
        assertEquals(BroadcasterState.FAILED, fixture.engine.state());

        assertTrue(fixture.admin.removeInterfaceExclusion("eth0").join().success());
        assertEquals(BroadcasterState.RUNNING, fixture.engine.state());
    }

    @Test
    @DisplayName("Explicitly enabling a broadcast that cannot start is reported and not saved")
    void rejectsEnablingBroadcastThatCannotStart() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.builder()
                .broadcastEnabled(false)
                .networkInterfaceExcludes(List.of("eth0", "docker0"))
                .build());

        assertFalse(fixture.admin.updateConfig("broadcast-enabled", b -> b.broadcastEnabled(true)).join().success());
        assertFalse(fixture.configStore.reload().broadcastEnabled());
    }

    @Test
    @DisplayName("An unknown interface is rejected even while the broadcast is off and cannot tell")
    void rejectsUnknownInterfaceWhileBroadcastIsOff() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.builder().broadcastEnabled(false).build());

        assertEquals("network.interface_not_found", fixture.admin.selectInterface("missing99").join().messageKey());
        assertEquals("auto", fixture.configStore.reload().networkInterface());
        assertTrue(fixture.admin.selectInterface("eth0").join().success());
        assertTrue(fixture.admin.selectInterface("auto").join().success());
        assertEquals("auto", fixture.configStore.reload().networkInterface());
    }

    @Test
    @DisplayName("The doctor waits on its own thread, one check at a time, while commands keep working")
    void doctorNeverBlocksTheBroadcastThread() throws IOException {
        Fixture fixture = createFixture(BroadcastConfig.defaults());
        fixture.admin.startBroadcasting().join();

        // The fixture runs asynchronous work on the calling thread, so waiting there would hang this test.
        CompletableFuture<AdminOperationResult<DoctorReport>> first = fixture.admin.runDoctor();
        assertFalse(first.isDone());
        assertEquals("command.doctor.already_running", fixture.admin.runDoctor().join().messageKey());
        assertTrue(fixture.admin.updateConfig("motd", b -> b.motd("Still working")).join().success());

        fixture.probe.gate.countDown();
        assertTrue(first.join().success());
        assertEquals("BLBX-Doctor", fixture.probe.thread);
        assertTrue(fixture.admin.runDoctor().join().success());
    }

    private Fixture createFixture(BroadcastConfig initialConfig) throws IOException {
        Path configFile = tempDir.resolve("config.yml");
        YamlConfigStore store = new YamlConfigStore(configFile, Runnable::run);
        store.save(initialConfig);

        YamlTranslationService translations = new YamlTranslationService(
                tempDir.resolve("languages"),
                false,
                BlbxLogger.noop()
        );

        MulticastTransport stubTransport = new MulticastTransport() {
            private volatile List<NetworkInterfaceDescriptor> active = List.of();

            @Override
            public void open(BroadcastConfig config, List<NetworkInterfaceDescriptor> interfaces) {
                this.active = List.copyOf(interfaces);
            }

            @Override
            public SendResult sendAll(byte[] payload, boolean ipv6) {
                return new SendResult(active.size(), 0);
            }

            @Override
            public List<NetworkInterfaceDescriptor> activeInterfaces() {
                return active;
            }

            @Override
            public void close() {
                this.active = List.of();
            }
        };

        BlbxScheduler inlineScheduler = new BlbxScheduler() {
            @Override
            public void runAsync(Runnable task) {
                task.run();
            }

            @Override
            public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
                return new ScheduledTaskHandle() {
                    private boolean cancelled;

                    @Override
                    public void cancel() {
                        cancelled = true;
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelled;
                    }
                };
            }

            @Override
            public void close() {
            }
        };

        LanBroadcastEngine engine = new LanBroadcastEngine(
                new LanPacketCodec(),
                () -> List.of(ETH0, DOCKER0),
                new com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector(),
                stubTransport,
                new ServerStatusProvider() {
                    @Override
                    public PlaceholderContext placeholderContext() {
                        return new PlaceholderContext(2, 20);
                    }

                    @Override
                    public int detectedServerPort() {
                        return 25565;
                    }
                },
                new CorePlaceholderResolver(),
                inlineScheduler,
                false,
                BlbxLogger.noop(),
                System::nanoTime,
                System::currentTimeMillis,
                TimeUnit.SECONDS.toNanos(5),
                TimeUnit.SECONDS.toNanos(10),
                TimeUnit.SECONDS.toNanos(5)
        );

        GatedProbe probe = new GatedProbe();
        DefaultBlbxAdminService admin = new DefaultBlbxAdminService(
                engine,
                store,
                () -> List.of(ETH0, DOCKER0),
                new com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                initialConfig,
                "2.1.0",
                probe
        );

        return new Fixture(configFile, store, translations, engine, admin, probe);
    }

    /** Waits until the test opens the gate, as a real check waits for the network. */
    private static final class GatedProbe implements LanProbe {
        private final CountDownLatch gate = new CountDownLatch(1);
        private volatile String thread;

        @Override
        public Capture listen(List<NetworkInterfaceDescriptor> interfaces, int advertisedPort, Duration duration)
                throws IOException {
            thread = Thread.currentThread().getName();
            try {
                gate.await();
            } catch (InterruptedException exception) {
                throw new IOException(exception);
            }
            return new Capture(Set.of(), Set.of());
        }

        @Override
        public Set<String> reachableHosts(Collection<String> hosts, int port, Duration timeout) {
            return Set.of();
        }
    }

    private record Fixture(
            Path configFile,
            YamlConfigStore configStore,
            YamlTranslationService translations,
            LanBroadcastEngine engine,
            DefaultBlbxAdminService admin,
            GatedProbe probe
    ) {
    }
}
