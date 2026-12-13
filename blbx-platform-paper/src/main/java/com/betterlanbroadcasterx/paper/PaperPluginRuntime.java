package com.betterlanbroadcasterx.paper;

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
import com.betterlanbroadcasterx.paper.command.PaperCommandExecutor;
import com.betterlanbroadcasterx.paper.gui.PaperGuiManager;
import com.betterlanbroadcasterx.paper.gui.PaperGuiSessionManager;
import com.betterlanbroadcasterx.paper.gui.PaperMenuRenderer;
import com.betterlanbroadcasterx.paper.platform.PaperMotdPlaceholderResolver;
import com.betterlanbroadcasterx.paper.platform.PaperServerStatusProvider;
import com.betterlanbroadcasterx.paper.platform.RuntimeEnvironmentDetector;
import com.betterlanbroadcasterx.paper.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import com.betterlanbroadcasterx.paper.scheduler.PlatformSchedulerFactory;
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

/**
 * Dependency-injectable lifecycle coordinator for the Paper/Purpur (and experimental Folia) adapter.
 *
 * <p>Provides deterministic startup with rollback on partial failure and idempotent shutdown so
 * threads, sockets, and GUI sessions are never abandoned.</p>
 */
public final class PaperPluginRuntime {

    public static final String PAPER_DEFAULT_CONFIG_RESOURCE = "/paper-default-config.yml";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;

    private final Plugin plugin;
    private final Server server;
    private final Path dataDirectory;
    private final String pluginVersion;
    private final BlbxLogger logger;
    private final RuntimeEnvironmentDetector environmentDetector;
    private final NetworkInterfaceProvider interfaceProvider;
    private final MulticastTransport transport;
    private final Clock clock;
    private final ConfigStore customConfigStore;

    private final AtomicBoolean operational = new AtomicBoolean(false);
    private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

    private ServerRuntimeFlavor runtimeFlavor;
    private PaperPlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private PaperServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private ControlPanelController controlPanelController;
    private PaperGuiSessionManager guiSessionManager;
    private PaperGuiManager guiManager;
    private BlbxCommandRouter commandRouter;
    private ScheduledTaskHandle sessionPurgeTask;

    public PaperPluginRuntime(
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
                new RuntimeEnvironmentDetector(),
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null
        );
    }

    PaperPluginRuntime(
            Plugin plugin,
            Server server,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            RuntimeEnvironmentDetector environmentDetector,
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
        this.environmentDetector = Objects.requireNonNull(environmentDetector, "environmentDetector must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.customConfigStore = customConfigStore;
    }

    /**
     * Initializes all plugin subsystems cleanly. Rolls back every created resource if any step fails.
     */
    public void startup() throws IOException {
        shutdownExecuted.set(false);
        try {
            Files.createDirectories(dataDirectory);

            runtimeFlavor = environmentDetector.detect();
            scheduler = PlatformSchedulerFactory.create(runtimeFlavor, plugin, server, logger);

            configStore = customConfigStore != null
                    ? customConfigStore
                    : new YamlConfigStore(
                            dataDirectory.resolve("config.yml"),
                            scheduler::runAsync,
                            PAPER_DEFAULT_CONFIG_RESOURCE
                    );
            BroadcastConfig loadedConfig = configStore.load();

            Path langDir = dataDirectory.resolve("lang");
            translationService = new YamlTranslationService(langDir, true, logger);
            TranslationReloadResult translationResult = translationService.reload();
            if (translationResult.hasErrors()) {
                logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                        + " invalid external file(s); built-in defaults remain active.");
            }

            statusProvider = new PaperServerStatusProvider(server);
            PaperMotdPlaceholderResolver motdResolver = new PaperMotdPlaceholderResolver(logger);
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
            guiSessionManager = new PaperGuiSessionManager(
                    clock,
                    PaperGuiSessionManager.DEFAULT_SESSION_TIMEOUT,
                    PaperGuiSessionManager.DEFAULT_TEXT_INPUT_TIMEOUT
            );
            PaperMenuRenderer menuRenderer = new PaperMenuRenderer(server, runtimeFlavor);
            guiManager = new PaperGuiManager(
                    controlPanelController,
                    menuRenderer,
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
                    runtimeFlavor.displayName()
            );

            registerListeners();
            registerCommands();

            sessionPurgeTask = scheduler.scheduleAtFixedRate(
                    guiSessionManager::purgeExpired,
                    SESSION_PURGE_INTERVAL,
                    SESSION_PURGE_INTERVAL
            );

            operational.set(true);
            TerminalBannerRenderer bannerRenderer = new TerminalBannerRenderer();
            TerminalBannerRenderer.emit(
                    logger,
                    bannerRenderer.renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            runtimeFlavor.displayName(),
                            safeServerVersion(),
                            adminService.activeLocale(),
                            translationResult.hasErrors(),
                            loadedConfig.broadcastEnabled(),
                            statusProvider.detectedServerPort(),
                            runtimeFlavor.isFolia() ? "Experimental (not production-certified)" : null
                    )),
                    false
            );

            if (loadedConfig.broadcastEnabled()) {
                engine.start(loadedConfig).whenComplete((ignored, error) -> {
                    if (error != null) {
                        logger.error("Automatic LAN multicast broadcast failed to start.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            String platformName = runtimeFlavor != null ? runtimeFlavor.displayName() : "Paper/Purpur";
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartupFailure(pluginVersion, platformName, exception.getMessage()),
                    true
            );
            logger.error("BetterLANBroadcasterX initialization stack trace:", exception);
            throw exception;
        }
    }

    /**
     * Idempotently stops broadcasting, cancels tasks, closes sockets, clears GUI sessions,
     * and shuts down the scheduler.
     */
    public void shutdown() {
        if (!shutdownExecuted.compareAndSet(false, true)) {
            return;
        }
        String platformName = runtimeFlavor != null ? runtimeFlavor.displayName() : "Paper/Purpur";
        rollbackResources();
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(pluginVersion, platformName),
                false
        );
    }

    private String safeServerVersion() {
        String version = server.getVersion();
        return (version == null || version.isBlank()) ? server.getName() : version;
    }

    public boolean isOperational() {
        return operational.get();
    }

    public ServerRuntimeFlavor runtimeFlavor() {
        return runtimeFlavor;
    }

    public PaperPlatformScheduler scheduler() {
        return scheduler;
    }

    public BlbxAdminService adminService() {
        return adminService;
    }

    public BlbxCommandRouter commandRouter() {
        return commandRouter;
    }

    public PaperGuiManager guiManager() {
        return guiManager;
    }

    public PaperGuiSessionManager guiSessionManager() {
        return guiSessionManager;
    }

    public LanBroadcastEngine engine() {
        return engine;
    }

    private void registerListeners() {
        server.getPluginManager().registerEvents(statusProvider, plugin);
        server.getPluginManager().registerEvents(guiManager, plugin);
    }

    private void registerCommands() {
        PluginCommand command = server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND);
        if (command == null) {
            throw new IllegalStateException(
                    "Primary command '/" + BlbxIdentity.PRIMARY_COMMAND + "' is missing from plugin.yml."
            );
        }
        PaperCommandExecutor executor = new PaperCommandExecutor(commandRouter, scheduler, logger);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void rollbackResources() {
        operational.set(false);

        if (sessionPurgeTask != null) {
            try {
                sessionPurgeTask.cancel();
            } catch (RuntimeException exception) {
                logger.warn("Error cancelling GUI session purge task.", exception);
            } finally {
                sessionPurgeTask = null;
            }
        }

        if (guiManager != null) {
            try {
                guiManager.closeAllSessions();
            } catch (RuntimeException exception) {
                logger.warn("Error clearing active GUI sessions.", exception);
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
                logger.warn("Error closing multicast transport during cleanup.", exception);
            }
        }

        if (scheduler != null) {
            try {
                scheduler.close();
            } catch (RuntimeException exception) {
                logger.warn("Error closing platform scheduler during cleanup.", exception);
            } finally {
                scheduler = null;
            }
        }
    }
}
