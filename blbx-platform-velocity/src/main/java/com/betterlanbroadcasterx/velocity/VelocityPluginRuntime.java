package com.betterlanbroadcasterx.velocity;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.config.LegacyConfigImporter;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.i18n.TranslationReloadResult;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import com.betterlanbroadcasterx.core.network.JvmNetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.network.NioDatagramMulticastTransport;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.MetricsToggle;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import com.betterlanbroadcasterx.core.ui.TerminalBannerRenderer;
import com.betterlanbroadcasterx.core.update.ModrinthUpdateSource;
import com.betterlanbroadcasterx.core.update.UpdateNotifier;
import com.betterlanbroadcasterx.core.update.UpdateSource;
import com.betterlanbroadcasterx.velocity.command.VelocityCommandAdapter;
import com.betterlanbroadcasterx.velocity.panel.VelocityChatControlPanel;
import com.betterlanbroadcasterx.velocity.platform.VelocityMotdPlaceholderResolver;
import com.betterlanbroadcasterx.velocity.platform.VelocityServerStatusProvider;
import com.betterlanbroadcasterx.velocity.scheduler.VelocityPlatformScheduler;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Dependency-injectable lifecycle coordinator for the Velocity proxy adapter.
 *
 * <p>Provides deterministic startup with complete rollback on partial failure and strictly idempotent
 * shutdown so sockets, tasks, commands, listeners, and chat panel sessions are never leaked.</p>
 */
public final class VelocityPluginRuntime {

    public static final String VELOCITY_DEFAULT_CONFIG_RESOURCE = "/velocity-default-config.yml";
    private static final String LEGACY_PLUGIN_ID = "betterlanbroadcaster";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;
    private static final LegacyComponentSerializer CLICKABLE_LINKS =
            LegacyComponentSerializer.builder().extractUrls().build();

    private final Object pluginInstance;
    private final ProxyServer proxyServer;
    private final Path dataDirectory;
    private final String pluginVersion;
    private final BlbxLogger logger;
    private final NetworkInterfaceProvider interfaceProvider;
    private final MulticastTransport transport;
    private final Clock clock;
    private final ConfigStore customConfigStore;
    private final UpdateSource.Factory updateSources;
    private final MetricsToggle metrics;

    private final AtomicBoolean operational = new AtomicBoolean(false);
    private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

    private VelocityPlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private VelocityServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private UpdateNotifier updateNotifier;
    private ControlPanelController controlPanelController;
    private TextControlPanelSessionManager panelSessionManager;
    private VelocityChatControlPanel chatControlPanel;
    private BlbxCommandRouter commandRouter;
    private VelocityCommandAdapter commandAdapter;
    private ScheduledTaskHandle sessionPurgeTask;
    private boolean commandsRegistered;
    private boolean listenerRegistered;

    public VelocityPluginRuntime(
            Object pluginInstance,
            ProxyServer proxyServer,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter
    ) {
        this(
                pluginInstance,
                proxyServer,
                dataDirectory,
                pluginVersion,
                logger,
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null,
                metricsStarter,
                ModrinthUpdateSource::new
        );
    }

    VelocityPluginRuntime(
            Object pluginInstance,
            ProxyServer proxyServer,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            Clock clock,
            ConfigStore customConfigStore,
            Supplier<Runnable> metricsStarter,
            UpdateSource.Factory updateSources
    ) {
        this.pluginInstance = Objects.requireNonNull(pluginInstance, "pluginInstance must not be null");
        this.proxyServer = Objects.requireNonNull(proxyServer, "proxyServer must not be null");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory must not be null");
        this.pluginVersion = Objects.requireNonNull(pluginVersion, "pluginVersion must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.customConfigStore = customConfigStore;
        this.updateSources = Objects.requireNonNull(updateSources, "updateSources must not be null");
        this.metrics = new MetricsToggle(metricsStarter, logger);
    }

    private ConfigStore openConfigStore() {
        YamlConfigStore store = new YamlConfigStore(
                dataDirectory.resolve("config.yml"),
                scheduler::runAsync,
                VELOCITY_DEFAULT_CONFIG_RESOURCE
        );
        new LegacyConfigImporter(logger).importInto(
                store, dataDirectory.resolveSibling(LEGACY_PLUGIN_ID).resolve("config.yml"));
        return store;
    }

    private void warnAboutLegacyPlugin() {
        if (proxyServer.getPluginManager().isLoaded(LEGACY_PLUGIN_ID)) {
            logger.warn("The old BetterLANBroadcaster 1.x plugin is also installed, so this proxy may be "
                    + "announced twice. Remove its JAR.");
        }
    }

    /**
     * Initializes every Velocity adapter subsystem and rolls back created resources if any step fails.
     */
    public void startup() throws IOException {
        shutdownExecuted.set(false);
        try {
            Files.createDirectories(dataDirectory);

            scheduler = new VelocityPlatformScheduler(pluginInstance, proxyServer, logger);

            configStore = customConfigStore != null ? customConfigStore : openConfigStore();
            BroadcastConfig loadedConfig = configStore.load();

            Path langDir = dataDirectory.resolve("lang");
            translationService = new YamlTranslationService(langDir, true, logger);
            TranslationReloadResult translationResult = translationService.reload();
            if (translationResult.hasErrors()) {
                logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                        + " invalid external file(s); built-in defaults remain active.");
            }

            statusProvider = new VelocityServerStatusProvider(proxyServer);
            VelocityMotdPlaceholderResolver motdResolver = new VelocityMotdPlaceholderResolver(
                    new CorePlaceholderResolver(ProtocolVersion.SUPPORTED_VERSION_STRING, "Velocity"),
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
                    updateSources.create("velocity", null),
                    translationService,
                    scheduler,
                    logger
            );
            defaultAdminService.onConfigChanged(this::applyOptionalFeatures);
            adminService = defaultAdminService;

            controlPanelController = new ControlPanelController(adminService, translationService, true);
            panelSessionManager = new TextControlPanelSessionManager(
                    clock,
                    TextControlPanelSessionManager.DEFAULT_SESSION_TIMEOUT,
                    TextControlPanelSessionManager.DEFAULT_TEXT_INPUT_TIMEOUT
            );
            chatControlPanel = new VelocityChatControlPanel(
                    proxyServer,
                    controlPanelController,
                    panelSessionManager,
                    translationService,
                    logger
            );
            commandRouter = new BlbxCommandRouter(
                    adminService,
                    translationService,
                    controlPanelController,
                    chatControlPanel,
                    "Velocity"
            );

            registerListeners();
            registerCommands();

            sessionPurgeTask = scheduler.scheduleProxyPeriodic(
                    panelSessionManager::purgeExpired,
                    SESSION_PURGE_INTERVAL,
                    SESSION_PURGE_INTERVAL
            );

            operational.set(true);
            String proxyVer = proxyServer.getVersion() != null && proxyServer.getVersion().getVersion() != null
                    ? proxyServer.getVersion().getName() + " " + proxyServer.getVersion().getVersion()
                    : "Velocity";
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            "Velocity",
                            proxyVer,
                            adminService.activeLocale(),
                            translationResult.hasErrors(),
                            loadedConfig.broadcastEnabled(),
                            statusProvider.detectedServerPort(),
                            null
                    )),
                    false
            );

            warnAboutLegacyPlugin();
            applyOptionalFeatures(loadedConfig);
            if (loadedConfig.broadcastEnabled()) {
                engine.startWithRetry(loadedConfig).whenComplete((ignored, error) -> {
                    if (error != null) {
                        logger.error("Automatic LAN multicast broadcast failed to start on Velocity.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartupFailure(pluginVersion, "Velocity", exception.getMessage()),
                    true
            );
            logger.error("BetterLANBroadcasterX (Velocity) initialization stack trace:", exception);
            throw exception;
        }
    }

    /**
     * Idempotently stops broadcasting, cancels tasks, unregisters listeners/commands, closes sockets,
     * clears chat panel sessions, and terminates the scheduler.
     */
    public void shutdown() {
        if (!shutdownExecuted.compareAndSet(false, true)) {
            return;
        }
        rollbackResources();
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(pluginVersion, "Velocity"),
                false
        );
    }

    /**
     * Tells an administrator who just reached their first server about an available update.
     */
    public void onPlayerJoin(Player player) {
        if (updateNotifier != null) {
            updateNotifier.noticeFor(player::hasPermission)
                    .ifPresent(notice -> player.sendMessage(CLICKABLE_LINKS.deserialize(notice)));
        }
    }

    private void applyOptionalFeatures(BroadcastConfig config) {
        metrics.setEnabled(config.metricsEnabled());
        updateNotifier.setEnabled(config.updateCheck());
    }

    public boolean isOperational() {
        return operational.get();
    }

    public VelocityPlatformScheduler scheduler() {
        return scheduler;
    }

    public BlbxAdminService adminService() {
        return adminService;
    }

    public BlbxCommandRouter commandRouter() {
        return commandRouter;
    }

    public VelocityCommandAdapter commandAdapter() {
        return commandAdapter;
    }

    public VelocityChatControlPanel chatControlPanel() {
        return chatControlPanel;
    }

    public TextControlPanelSessionManager panelSessionManager() {
        return panelSessionManager;
    }

    public LanBroadcastEngine engine() {
        return engine;
    }

    private void registerListeners() {
        if (proxyServer.getEventManager() == null) {
            throw new IllegalStateException("Velocity EventManager is unavailable.");
        }
        proxyServer.getEventManager().register(pluginInstance, chatControlPanel);
        listenerRegistered = true;
    }

    private void registerCommands() {
        CommandManager commandManager = proxyServer.getCommandManager();
        if (commandManager == null) {
            throw new IllegalStateException("Velocity CommandManager is unavailable.");
        }
        commandAdapter = new VelocityCommandAdapter(commandRouter, chatControlPanel, logger);
        CommandMeta meta = commandManager.metaBuilder(BlbxIdentity.PRIMARY_COMMAND)
                .aliases(BlbxIdentity.COMMAND_ALIASES.toArray(String[]::new))
                .plugin(pluginInstance)
                .build();
        commandManager.register(meta, commandAdapter);
        commandsRegistered = true;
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
                logger.warn("Error cancelling Velocity session purge task.", exception);
            } finally {
                sessionPurgeTask = null;
            }
        }

        if (chatControlPanel != null) {
            try {
                chatControlPanel.closeAllSessions();
            } catch (RuntimeException exception) {
                logger.warn("Error clearing Velocity chat Control Panel sessions.", exception);
            }
        }

        if (commandsRegistered && proxyServer.getCommandManager() != null) {
            try {
                proxyServer.getCommandManager().unregister(BlbxIdentity.PRIMARY_COMMAND);
                for (String alias : BlbxIdentity.COMMAND_ALIASES) {
                    proxyServer.getCommandManager().unregister(alias);
                }
            } catch (RuntimeException exception) {
                logger.warn("Error unregistering Velocity commands during cleanup.", exception);
            } finally {
                commandsRegistered = false;
            }
        }

        if (listenerRegistered && proxyServer.getEventManager() != null && chatControlPanel != null) {
            try {
                proxyServer.getEventManager().unregisterListener(pluginInstance, chatControlPanel);
            } catch (RuntimeException exception) {
                logger.warn("Error unregistering Velocity listener during cleanup.", exception);
            } finally {
                listenerRegistered = false;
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
                logger.warn("Error closing Velocity platform scheduler during cleanup.", exception);
            } finally {
                scheduler = null;
            }
        }
    }
}
