package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.compat.paper.FoliaRegionScheduler;
import com.betterlanbroadcasterx.bukkit.compat.paper.PaperAdventureMenuRenderer;
import com.betterlanbroadcasterx.bukkit.compat.paper.PaperAsyncChatListener;
import com.betterlanbroadcasterx.bukkit.gui.LegacyBukkitChatListener;
import com.betterlanbroadcasterx.bukkit.gui.LegacyBukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.BukkitRuntimeCapabilities;
import com.betterlanbroadcasterx.bukkit.platform.RuntimeEnvironmentDetector;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitMainThreadScheduler;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import com.betterlanbroadcasterx.core.update.UpdateSource;
import org.bukkit.Server;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BukkitPluginRuntimeTest {

    private static final UpdateSource.Factory NO_UPDATES = (loader, minecraftVersion) -> UpdateSource.none();

    @TempDir
    Path tempDir;

    @Test
    void spigotRuntimeSelectsPureBukkitAdaptersAndGeneratesDefaultConfig() throws Exception {
        Server server = mockStandardServer("CraftBukkit", "git-Spigot-1.18.2");
        Plugin plugin = mockEnabledPlugin();
        PluginCommand pluginCommand = mock(PluginCommand.class);
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(pluginCommand);

        MulticastTransport transport = mock(MulticastTransport.class);
        NetworkInterfaceProvider interfaceProvider = () -> List.of(
                new NetworkInterfaceDescriptor("eth0", "Ethernet 0", List.of("192.168.1.20"), true, false, true, false, false)
        );

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.SPIGOT_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::legacyBukkitOnly,
                interfaceProvider,
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();

            assertTrue(runtime.isOperational());
            assertEquals(ServerRuntimeFlavor.SPIGOT, runtime.runtimeFlavor());
            assertInstanceOf(BukkitMainThreadScheduler.class, runtime.scheduler());
            assertFalse(runtime.scheduler().isFolia());
            assertInstanceOf(LegacyBukkitMenuRenderer.class, runtime.menuRenderer());
            assertInstanceOf(LegacyBukkitChatListener.class, runtime.chatListener());
            assertEquals(SupportedLocale.resolveConfigured("auto"), runtime.adminService().activeLocale());
            assertTrue(Files.isRegularFile(tempDir.resolve("config.yml")));
            assertTrue(Files.isDirectory(tempDir.resolve("lang")));
            assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("pt-BR.yml")));
            assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("en-US.yml")));

            String generatedConfig = Files.readString(tempDir.resolve("config.yml"), StandardCharsets.UTF_8);
            assertTrue(generatedConfig.contains("language: auto"));

            verify(pluginCommand).setExecutor(any(CommandExecutor.class));
            verify(pluginCommand).setTabCompleter(any(TabCompleter.class));
            // statusProvider + guiManager + chatListener + update notice
            verify(server.getPluginManager(), times(4)).registerEvents(any(Listener.class), eq(plugin));
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void paperRuntimeActivatesIsolatedAdventureRendererAndAsyncChatListener() throws Exception {
        Server server = mockStandardServer("Paper", "git-Paper-497 (MC: 1.20.4)");
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertEquals(ServerRuntimeFlavor.PAPER, runtime.runtimeFlavor());
            assertInstanceOf(BukkitMainThreadScheduler.class, runtime.scheduler());
            assertInstanceOf(PaperAdventureMenuRenderer.class, runtime.menuRenderer());
            assertInstanceOf(PaperAsyncChatListener.class, runtime.chatListener());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void startupPreservesLegacyLanguageCodeInExistingConfigOnPurpur() throws Exception {
        Files.writeString(
                tempDir.resolve("config.yml"),
                """
                broadcast-enabled: false
                broadcast-delay-ms: 1500
                broadcast-port: 25565
                multicast-address: "224.0.2.60"
                multicast-port: 4445
                ttl: 1
                motd: "Legacy Server"
                language: "en"
                """,
                StandardCharsets.UTF_8
        );

        Server server = mockStandardServer("Purpur", "git-Purpur-2176 (MC: 1.20.4)");
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PURPUR_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertEquals(ServerRuntimeFlavor.PURPUR, runtime.runtimeFlavor());
            assertEquals(SupportedLocale.EN_US, runtime.adminService().activeLocale());
            assertFalse(runtime.adminService().currentConfig().broadcastEnabled());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void metricsFollowTheConfigurationAndStopOnShutdown() throws Exception {
        Server server = mockStandardServer("Paper", "git-Paper-497");
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));
        AtomicInteger started = new AtomicInteger();
        AtomicInteger stopped = new AtomicInteger();
        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                mockEnabledPlugin(), server, tempDir, "2.4.0", BlbxLogger.noop(),
                () -> {
                    started.incrementAndGet();
                    return stopped::incrementAndGet;
                },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper, List::of, mock(MulticastTransport.class), Clock.systemUTC(), null,
                NO_UPDATES
        );

        runtime.startup();
        assertEquals(1, started.get());
        assertTrue(runtime.adminService().updateConfig("metrics-enabled", builder -> builder.metricsEnabled(false)).join().success());
        assertEquals(1, stopped.get());
        assertTrue(runtime.adminService().updateConfig("metrics-enabled", builder -> builder.metricsEnabled(true)).join().success());
        runtime.shutdown();
        assertEquals(2, started.get());
        assertEquals(2, stopped.get());
    }

    @Test
    void shutdownIsIdempotentAndClosesTransportOnce() throws Exception {
        Server server = mockStandardServer("Paper", "git-Paper-497");
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));
        MulticastTransport transport = mock(MulticastTransport.class);

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        runtime.startup();
        assertTrue(runtime.isOperational());

        runtime.shutdown();
        runtime.shutdown();
        runtime.shutdown();

        assertFalse(runtime.isOperational());
        verify(transport, times(1)).close();
    }

    @Test
    void startupFailureOnMissingCommandRollsBackCreatedResources() throws Exception {
        Server server = mockStandardServer("Spigot", "git-Spigot");
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(null);
        MulticastTransport transport = mock(MulticastTransport.class);

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.SPIGOT_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::legacyBukkitOnly,
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        assertThrows(IllegalStateException.class, runtime::startup);
        assertFalse(runtime.isOperational());
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void startupFailureOnInvalidYamlDoesNotOverwriteUserConfigAndRollsBack() throws Exception {
        Path configFile = tempDir.resolve("config.yml");
        String malformed = "broadcast-enabled: [broken_yaml";
        Files.writeString(configFile, malformed, StandardCharsets.UTF_8);

        Server server = mockStandardServer("Paper", "git-Paper");
        Plugin plugin = mockEnabledPlugin();
        MulticastTransport transport = mock(MulticastTransport.class);

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                transport,
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        assertThrows(IOException.class, runtime::startup);
        assertFalse(runtime.isOperational());
        assertEquals(malformed, Files.readString(configFile, StandardCharsets.UTF_8));
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void startupFailureOnPersistenceStoreLoadRollsBackCleanly() throws Exception {
        Server server = mockStandardServer("Paper", "git-Paper");
        Plugin plugin = mockEnabledPlugin();
        MulticastTransport transport = mock(MulticastTransport.class);
        ConfigStore failingStore = mock(ConfigStore.class);
        doThrow(new IOException("Simulated disk error")).when(failingStore).load();

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                transport,
                Clock.systemUTC(),
                failingStore,
                NO_UPDATES
        );

        assertThrows(IOException.class, runtime::startup);
        assertFalse(runtime.isOperational());
        verify(transport, atLeastOnce()).close();
    }

    @Test
    void persistenceFailureDuringAdminMutationReportsErrorWithoutBreakingRuntime() throws Exception {
        Server server = mockStandardServer("Paper", "git-Paper");
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        ConfigStore flakyStore = mock(ConfigStore.class);
        BroadcastConfig initial = BroadcastConfig.defaults().toBuilder().broadcastEnabled(false).build();
        when(flakyStore.load()).thenReturn(initial);
        when(flakyStore.saveAsync(any(BroadcastConfig.class)))
                .thenReturn(CompletableFuture.failedFuture(new IOException("Read-only filesystem")));

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.PAPER_GLOBAL_CONFIG_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                flakyStore,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertTrue(runtime.isOperational());
            var result = runtime.adminService().updateConfig("motd", b -> b.motd("New MOTD")).join();
            assertFalse(result.success());
            assertNotNull(result.errorDetail());
            assertTrue(runtime.isOperational());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void foliaRuntimeUsesIsolatedFoliaRegionSchedulerAndNeverCallsBukkitScheduler() throws Exception {
        Server server = mock(Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        GlobalRegionScheduler globalRegionScheduler = mock(GlobalRegionScheduler.class);
        AsyncScheduler asyncScheduler = mock(AsyncScheduler.class);

        when(server.getPluginManager()).thenReturn(pluginManager);
        when(server.getOnlinePlayers()).thenReturn(Collections.emptyList());
        when(server.getMaxPlayers()).thenReturn(20);
        when(server.getPort()).thenReturn(25565);
        when(server.getName()).thenReturn("Folia");
        when(server.getVersion()).thenReturn("1.21.11-Folia");
        when(server.getGlobalRegionScheduler()).thenReturn(globalRegionScheduler);
        when(server.getAsyncScheduler()).thenReturn(asyncScheduler);
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        Plugin plugin = mockEnabledPlugin();
        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "2.1.0",
                BlbxLogger.noop(),
                () -> () -> { },
                new RuntimeEnvironmentDetector(RuntimeEnvironmentDetector.FOLIA_REGIONIZED_SERVER_CLASS::equals),
                BukkitRuntimeCapabilities::fullPaper,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null,
                NO_UPDATES
        );

        try {
            runtime.startup();
            assertEquals(ServerRuntimeFlavor.FOLIA_EXPERIMENTAL, runtime.runtimeFlavor());
            assertInstanceOf(FoliaRegionScheduler.class, runtime.scheduler());
            assertTrue(runtime.scheduler().isFolia());
            verify(server, never()).getScheduler();
        } finally {
            runtime.shutdown();
        }
    }

    private static Server mockStandardServer(String name, String version) {
        Server server = mock(Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        BukkitScheduler bukkitScheduler = mock(BukkitScheduler.class);
        when(server.getPluginManager()).thenReturn(pluginManager);
        when(server.getScheduler()).thenReturn(bukkitScheduler);
        when(server.getOnlinePlayers()).thenReturn(Collections.emptyList());
        when(server.getMaxPlayers()).thenReturn(50);
        when(server.getPort()).thenReturn(25565);
        when(server.getName()).thenReturn(name);
        when(server.getVersion()).thenReturn(version);
        return server;
    }

    private static Plugin mockEnabledPlugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);
        return plugin;
    }
}
