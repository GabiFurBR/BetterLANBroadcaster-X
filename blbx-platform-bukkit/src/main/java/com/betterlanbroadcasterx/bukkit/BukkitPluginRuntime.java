package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.command.BukkitCommandExecutor;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiSessionManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bukkit.platform.BukkitServerStatusProvider;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.i18n.TranslationReloadResult;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.network.JvmNetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.network.NioDatagramMulticastTransport;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import com.betterlanbroadcasterx.core.ui.TerminalBannerRenderer;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Dependency-injectable lifecycle coordinator for the Bukkit/Spigot adapter.
 *
 * <p>Explicitly refuses to run unsafely on Folia (detecting {@code RegionizedServer}) and directs
 * operators to the dedicated Paper/Folia experimental artifact instead.</p>
 */
public final class BukkitPluginRuntime {

    public static final String BUKKIT_DEFAULT_CONFIG_RESOURCE = "/bukkit-default-config.yml";
    private static final String FOLIA_MARKER_CLASS = "io.papermc.paper.threadedregions.RegionizedServer";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;

    private final Plugin plugin;
    private final Server server;
    private final Path dataDirectory;
    private final String pluginVersion;
    private final BlbxLogger logger;
    private final BooleanSupplier foliaDetector;
    private final NetworkInterfaceProvider interfaceProvider;
    private final MulticastTransport transport;
    private final Clock clock;
    private final ConfigStore customConfigStore;

    private final AtomicBoolean operational = new AtomicBoolean(false);
    private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

    private BukkitPlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private BukkitServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private ControlPanelController controlPanelController;
    private BukkitGuiSessionManager guiSessionManager;
    private BukkitGuiManager guiManager;
    private BlbxCommandRouter commandRouter;
    private ScheduledTaskHandle sessionPurgeTask;

    public BukkitPluginRuntime(
            Plugin plugin,
            Server server,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger
    ) {
        this(
                plugin,
                server,
                dataDirectory,
                pluginVersion,
                logger,
                BukkitPluginRuntime::isFoliaPresent,
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null
        );
    }

    BukkitPluginRuntime(
            Plugin plugin,
            Server server,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            BooleanSupplier foliaDetector,
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            Clock clock,
            ConfigStore customConfigStore
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory must not be null");
        this.pluginVersion = Objects.requireNonNull(pluginVersion, "pluginVersion must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.foliaDetector = Objects.requireNonNull(foliaDetector, "foliaDetector must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.customConfigStore = customConfigStore;
    }

    public void startup() throws IOException {
        shutdownExecuted.set(false);
        try {
            if (foliaDetector.getAsBoolean()) {
                throw new IllegalStateException(
                        "The Bukkit/Spigot JAR does not support Folia. Use the dedicated Folia experimental artifact instead."
                );
            }

            Files.createDirectories(dataDirectory);
            scheduler = new BukkitPlatformScheduler(plugin, server, logger);

            configStore = customConfigStore != null
                    ? customConfigStore
                    : new YamlConfigStore(
                            dataDirectory.resolve("config.yml"),
                            scheduler::runAsync,
                            BUKKIT_DEFAULT_CONFIG_RESOURCE
                    );
            BroadcastConfig loadedConfig = configStore.load();

            Path langDir = dataDirectory.resolve("lang");
            translationService = new YamlTranslationService(langDir, true, logger);
            TranslationReloadResult translationResult = translationService.reload();
            if (translationResult.hasErrors()) {
                logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                        + " invalid external file(s); built-in defaults remain active.");
            }

            statusProvider = new BukkitServerStatusProvider(server);
            BukkitMotdPlaceholderResolver motdResolver = new BukkitMotdPlaceholderResolver();
            NetworkInterfaceSelector interfaceSelector = new NetworkInterfaceSelector();

            engine = new LanBroadcastEngine(
                    new LanPacketCodec(),
                    interfaceProvider,
                    interfaceSelector,
                    transport,
                    statusProvider,
                    motdResolver,
                    scheduler,
                    false,
                    logger,
                    System::nanoTime,
                    clock::millis,
                    LanBroadcastEngine.DEFAULT_RECOVERY_THROTTLE_NANOS,
                    LanBroadcastEngine.DEFAULT_FAILURE_LOG_THROTTLE_NANOS,
                    LanBroadcastEngine.DEFAULT_DEBUG_LOG_THROTTLE_NANOS
            );

            adminService = new DefaultBlbxAdminService(
                    engine,
                    configStore,
                    interfaceProvider,
                    interfaceSelector,
                    translationService,
                    logger,
                    scheduler::runAsync,
                    loadedConfig,
                    pluginVersion
            );

            controlPanelController = new ControlPanelController(adminService, translationService);
            guiSessionManager = new BukkitGuiSessionManager(
                    clock,
                    BukkitGuiSessionManager.DEFAULT_SESSION_TIMEOUT,
                    BukkitGuiSessionManager.DEFAULT_TEXT_INPUT_TIMEOUT
            );
            guiManager = new BukkitGuiManager(
                    controlPanelController,
                    new BukkitMenuRenderer(server),
                    guiSessionManager,
                    scheduler,
                    translationService,
                    logger
            );
            commandRouter = new BlbxCommandRouter(
                    adminService,
                    translationService,
                    controlPanelController,
                    guiManager,
                    "Bukkit/Spigot"
            );

            server.getPluginManager().registerEvents(statusProvider, plugin);
            server.getPluginManager().registerEvents(guiManager, plugin);

            PluginCommand command = server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND);
            if (command == null) {
                throw new IllegalStateException(
                        "Primary command '/" + BlbxIdentity.PRIMARY_COMMAND + "' is missing from plugin.yml."
                );
            }
            BukkitCommandExecutor executor = new BukkitCommandExecutor(commandRouter, scheduler, logger);
            command.setExecutor(executor);
            command.setTabCompleter(executor);

            sessionPurgeTask = scheduler.scheduleAtFixedRate(
                    guiSessionManager::purgeExpired,
                    SESSION_PURGE_INTERVAL,
                    SESSION_PURGE_INTERVAL
            );

            operational.set(true);
            String serverVer = (server.getVersion() != null && !server.getVersion().isBlank())
                    ? server.getVersion()
                    : server.getName();
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            "Bukkit/Spigot",
                            serverVer,
                            adminService.activeLocale(),
                            translationResult.hasErrors(),
                            loadedConfig.broadcastEnabled(),
                            statusProvider.detectedServerPort(),
                            null
                    )),
                    false
            );

            if (loadedConfig.broadcastEnabled()) {
                engine.start(loadedConfig).whenComplete((ignored, error) -> {
                    if (error != null) {
                        logger.error("Automatic LAN multicast broadcast failed to start on Bukkit/Spigot.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartupFailure(pluginVersion, "Bukkit/Spigot", exception.getMessage()),
                    true
            );
            logger.error("BetterLANBroadcasterX (Bukkit/Spigot) initialization stack trace:", exception);
            throw exception;
        }
    }

    public void shutdown() {
        if (!shutdownExecuted.compareAndSet(false, true)) {
            return;
        }
        rollbackResources();
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(pluginVersion, "Bukkit/Spigot"),
                false
        );
    }

    public boolean isOperational() {
        return operational.get();
    }

    public BukkitPlatformScheduler scheduler() {
        return scheduler;
    }

    public BlbxAdminService adminService() {
        return adminService;
    }

    public BlbxCommandRouter commandRouter() {
        return commandRouter;
    }

    public BukkitGuiManager guiManager() {
        return guiManager;
    }

    private void rollbackResources() {
        operational.set(false);

        if (sessionPurgeTask != null) {
            try {
                sessionPurgeTask.cancel();
            } catch (RuntimeException exception) {
                logger.warn("Error cancelling Bukkit session purge task.", exception);
            } finally {
                sessionPurgeTask = null;
            }
        }

        if (guiManager != null) {
            try {
                guiManager.closeAllSessions();
            } catch (RuntimeException exception) {
                logger.warn("Error clearing Bukkit GUI sessions.", exception);
            }
        }

        boolean transportClosedByEngine = false;
        if (engine != null) {
            try {
                engine.shutdown().get(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS);
                transportClosedByEngine = true;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                logger.warn("Interrupted while waiting for LanBroadcastEngine shutdown.", exception);
            } catch (Exception exception) {
                logger.warn("Error shutting down LanBroadcastEngine cleanly.", exception);
            } finally {
                engine = null;
            }
        }

        if (!transportClosedByEngine) {
            try {
                transport.close();
            } catch (IOException | RuntimeException exception) {
                logger.warn("Error closing multicast transport during Bukkit cleanup.", exception);
            }
        }

        if (scheduler != null) {
            try {
                scheduler.close();
            } catch (RuntimeException exception) {
                logger.warn("Error closing Bukkit scheduler during cleanup.", exception);
            } finally {
                scheduler = null;
            }
        }
    }

    private static boolean isFoliaPresent() {
        try {
            Class.forName(FOLIA_MARKER_CLASS, false, BukkitPluginRuntime.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }
}
