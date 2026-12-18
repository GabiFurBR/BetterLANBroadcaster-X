package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.command.BukkitCommandExecutor;
import com.betterlanbroadcasterx.bukkit.compat.paper.PaperCompatFactory;
import com.betterlanbroadcasterx.bukkit.compat.papi.PlaceholderApiBridge;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiSessionManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.gui.LegacyBukkitChatListener;
import com.betterlanbroadcasterx.bukkit.gui.LegacyBukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMessageDispatcher;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bukkit.platform.BukkitRuntimeCapabilities;
import com.betterlanbroadcasterx.bukkit.platform.BukkitServerStatusProvider;
import com.betterlanbroadcasterx.bukkit.platform.PlaceholderApiMotd;
import com.betterlanbroadcasterx.bukkit.platform.RuntimeEnvironmentDetector;
import com.betterlanbroadcasterx.bukkit.platform.ServerRuntimeFlavor;
import com.betterlanbroadcasterx.bukkit.platform.UpdateNoticeListener;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.bukkit.scheduler.PlatformSchedulerFactory;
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
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.MetricsToggle;
import com.betterlanbroadcasterx.core.platform.MinecraftVersion;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import com.betterlanbroadcasterx.core.ui.TerminalBannerRenderer;
import com.betterlanbroadcasterx.core.update.ModrinthUpdateSource;
import com.betterlanbroadcasterx.core.update.UpdateNotifier;
import com.betterlanbroadcasterx.core.update.UpdateSource;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Dependency-injectable lifecycle coordinator for the unified Bukkit-ecosystem adapter
 * (Bukkit, CraftBukkit, Spigot, Paper, Purpur, and experimental Folia).
 *
 * <p>Selects standard Bukkit APIs on Bukkit/Spigot without loading any Paper/Adventure/Folia classes,
 * automatically activates isolated Paper Adventure adapters on Paper/Purpur, and activates the
 * isolated Folia regionized scheduler when running on Folia.</p>
 */
public final class BukkitPluginRuntime {

    public static final String BUKKIT_DEFAULT_CONFIG_RESOURCE = "/bukkit-default-config.yml";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;

    private final Plugin plugin;
    private final Server server;
    private final Path dataDirectory;
    private final String pluginVersion;
    private final BlbxLogger logger;
    private final RuntimeEnvironmentDetector environmentDetector;
    private final Supplier<BukkitRuntimeCapabilities> capabilitiesSupplier;
    private final NetworkInterfaceProvider interfaceProvider;
    private final MulticastTransport transport;
    private final Clock clock;
    private final ConfigStore customConfigStore;
    private final UpdateSource.Factory updateSources;
    private final MetricsToggle metrics;

    private final AtomicBoolean operational = new AtomicBoolean(false);
    private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

    private ServerRuntimeFlavor runtimeFlavor;
    private BukkitRuntimeCapabilities capabilities;
    private BukkitPlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private BukkitServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private UpdateNotifier updateNotifier;
    private ControlPanelController controlPanelController;
    private BukkitGuiSessionManager guiSessionManager;
    private BukkitMenuRenderer menuRenderer;
    private BukkitMessageDispatcher messageDispatcher;
    private BukkitGuiManager guiManager;
    private Listener chatListener;
    private BlbxCommandRouter commandRouter;
    private ScheduledTaskHandle sessionPurgeTask;

    /**
     * @param metricsStarter starts a bStats session and returns the action that stops it
     */
    public BukkitPluginRuntime(
            Plugin plugin,
            Server server,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter
    ) {
        this(
                plugin,
                server,
                dataDirectory,
                pluginVersion,
                logger,
                metricsStarter,
                new RuntimeEnvironmentDetector(),
                BukkitRuntimeCapabilities::detect,
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null,
                ModrinthUpdateSource::new
        );
    }

    BukkitPluginRuntime(
            Plugin plugin,
            Server server,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter,
            RuntimeEnvironmentDetector environmentDetector,
            Supplier<BukkitRuntimeCapabilities> capabilitiesSupplier,
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            Clock clock,
            ConfigStore customConfigStore,
            UpdateSource.Factory updateSources
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        this.server = Objects.requireNonNull(server, "server must not be null");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory must not be null");
        this.pluginVersion = Objects.requireNonNull(pluginVersion, "pluginVersion must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.environmentDetector = Objects.requireNonNull(environmentDetector, "environmentDetector must not be null");
        this.capabilitiesSupplier = Objects.requireNonNull(capabilitiesSupplier, "capabilitiesSupplier must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.customConfigStore = customConfigStore;
        this.updateSources = Objects.requireNonNull(updateSources, "updateSources must not be null");
        this.metrics = new MetricsToggle(metricsStarter, logger);
    }

    /**
     * Initializes every subsystem cleanly and rolls back all created resources if any step fails.
     */
    public void startup() throws IOException {
        shutdownExecuted.set(false);
        try {
            Files.createDirectories(dataDirectory);

            runtimeFlavor = environmentDetector.detect();
            capabilities = Objects.requireNonNull(capabilitiesSupplier.get(), "capabilities must not be null");
            scheduler = PlatformSchedulerFactory.create(runtimeFlavor, plugin, server, logger);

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
            UnaryOperator<String> miniMessageBridge = capabilities.adventureMiniMessage()
                    ? PaperCompatFactory.createMiniMessageBridge()
                    : null;
            BukkitMotdPlaceholderResolver motdResolver = new BukkitMotdPlaceholderResolver(
                    new CorePlaceholderResolver(
                            MinecraftVersion.releaseNumber(server.getBukkitVersion()),
                            runtimeFlavor.softwareName()
                    ),
                    createPlaceholderApiMotd(),
                    miniMessageBridge,
                    logger
            );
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

            DefaultBlbxAdminService defaultAdminService = new DefaultBlbxAdminService(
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
            updateNotifier = new UpdateNotifier(
                    pluginVersion,
                    updateSources.create("bukkit", server.getBukkitVersion()),
                    translationService,
                    scheduler,
                    logger
            );
            defaultAdminService.onConfigChanged(this::applyOptionalServices);
            adminService = defaultAdminService;

            controlPanelController = new ControlPanelController(adminService, translationService, true);
            guiSessionManager = new BukkitGuiSessionManager(
                    clock,
                    BukkitGuiSessionManager.DEFAULT_SESSION_TIMEOUT,
                    BukkitGuiSessionManager.DEFAULT_TEXT_INPUT_TIMEOUT
            );

            messageDispatcher = capabilities.paperAdventureMessaging()
                    ? PaperCompatFactory.createAdventureMessageDispatcher()
                    : BukkitMessageDispatcher.legacy();

            menuRenderer = capabilities.paperAdventureInventory()
                    ? PaperCompatFactory.createAdventureMenuRenderer(server, runtimeFlavor)
                    : new LegacyBukkitMenuRenderer(server, runtimeFlavor);

            guiManager = new BukkitGuiManager(
                    controlPanelController,
                    menuRenderer,
                    guiSessionManager,
                    scheduler,
                    messageDispatcher,
                    translationService,
                    logger
            );

            chatListener = capabilities.paperAsyncChat()
                    ? PaperCompatFactory.createAsyncChatListener(guiManager)
                    : new LegacyBukkitChatListener(guiManager);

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
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            runtimeFlavor.displayName(),
                            safeServerVersion(),
                            adminService.activeLocale(),
                            translationResult.hasErrors(),
                            loadedConfig.broadcastEnabled(),
                            statusProvider.detectedServerPort(),
                            runtimeFlavor.isFolia() ? "Experimental (initial homologation on 1.21.11)" : null
                    )),
                    false
            );

            applyOptionalServices(loadedConfig);
            if (loadedConfig.broadcastEnabled()) {
                engine.startWithRetry(loadedConfig).whenComplete((ignored, error) -> {
                    if (error != null) {
                        logger.error("Automatic LAN multicast broadcast failed to start.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            String platformName = runtimeFlavor != null ? runtimeFlavor.displayName() : "Bukkit";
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
        String platformName = runtimeFlavor != null ? runtimeFlavor.displayName() : "Bukkit";
        rollbackResources();
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(pluginVersion, platformName),
                false
        );
    }

    private PlaceholderApiMotd createPlaceholderApiMotd() {
        if (!server.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return null;
        }
        logger.info("PlaceholderAPI found: its placeholders work in the MOTD.");
        return new PlaceholderApiMotd(new PlaceholderApiBridge(), scheduler::runGlobal, System::nanoTime, logger);
    }

    private String safeServerVersion() {
        String version = server.getVersion();
        return (version == null || version.isBlank()) ? server.getName() : version;
    }

    private void applyOptionalServices(BroadcastConfig config) {
        metrics.setEnabled(config.metricsEnabled());
        updateNotifier.setEnabled(config.updateCheck());
    }

    public boolean isOperational() {
        return operational.get();
    }

    public ServerRuntimeFlavor runtimeFlavor() {
        return runtimeFlavor;
    }

    public BukkitRuntimeCapabilities capabilities() {
        return capabilities;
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

    public BukkitGuiSessionManager guiSessionManager() {
        return guiSessionManager;
    }

    public BukkitMenuRenderer menuRenderer() {
        return menuRenderer;
    }

    public Listener chatListener() {
        return chatListener;
    }

    public LanBroadcastEngine engine() {
        return engine;
    }

    private void registerListeners() {
        server.getPluginManager().registerEvents(statusProvider, plugin);
        server.getPluginManager().registerEvents(guiManager, plugin);
        server.getPluginManager().registerEvents(chatListener, plugin);
        server.getPluginManager().registerEvents(new UpdateNoticeListener(updateNotifier, messageDispatcher), plugin);
    }

    private void registerCommands() {
        PluginCommand command = server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND);
        if (command == null) {
            throw new IllegalStateException(
                    "Primary command '/" + BlbxIdentity.PRIMARY_COMMAND + "' is missing from plugin.yml."
            );
        }
        BukkitCommandExecutor executor = new BukkitCommandExecutor(commandRouter, scheduler, messageDispatcher, logger);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void rollbackResources() {
        operational.set(false);
        metrics.setEnabled(false);
        if (updateNotifier != null) {
            updateNotifier.setEnabled(false);
        }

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
