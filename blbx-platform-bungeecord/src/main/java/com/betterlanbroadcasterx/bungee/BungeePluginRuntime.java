package com.betterlanbroadcasterx.bungee;

import com.betterlanbroadcasterx.bungee.command.BungeeCommandAdapter;
import com.betterlanbroadcasterx.bungee.panel.BungeeChatControlPanel;
import com.betterlanbroadcasterx.bungee.platform.BungeeMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bungee.platform.BungeeServerStatusProvider;
import com.betterlanbroadcasterx.bungee.platform.UpdateNoticeListener;
import com.betterlanbroadcasterx.bungee.scheduler.BungeePlatformScheduler;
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
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.PluginManager;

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
 * Dependency-injectable lifecycle coordinator for BungeeCord and Waterfall (legacy) proxies.
 */
public final class BungeePluginRuntime {

    public static final String BUNGEE_DEFAULT_CONFIG_RESOURCE = "/bungee-default-config.yml";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;

    private final Plugin plugin;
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

    private BungeePlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private BungeeServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private UpdateNotifier updateNotifier;
    private UpdateNoticeListener updateNoticeListener;
    private ControlPanelController controlPanelController;
    private TextControlPanelSessionManager panelSessionManager;
    private BungeeChatControlPanel chatControlPanel;
    private BlbxCommandRouter commandRouter;
    private BungeeCommandAdapter commandAdapter;
    private ScheduledTaskHandle sessionPurgeTask;
    private boolean commandsRegistered;
    private boolean listenerRegistered;

    /**
     * @param metricsStarter starts a bStats session and returns the action that stops it
     */
    public BungeePluginRuntime(
            Plugin plugin,
            ProxyServer proxyServer,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter
    ) {
        this(
                plugin,
                proxyServer,
                dataDirectory,
                pluginVersion,
                logger,
                metricsStarter,
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null,
                ModrinthUpdateSource::new
        );
    }

    BungeePluginRuntime(
            Plugin plugin,
            ProxyServer proxyServer,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter,
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            Clock clock,
            ConfigStore customConfigStore,
            UpdateSource.Factory updateSources
    ) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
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

    public void startup() throws IOException {
        shutdownExecuted.set(false);
        try {
            Files.createDirectories(dataDirectory);
            scheduler = new BungeePlatformScheduler(plugin, proxyServer, logger);

            configStore = customConfigStore != null
                    ? customConfigStore
                    : new YamlConfigStore(
                            dataDirectory.resolve("config.yml"),
                            scheduler::runAsync,
                            BUNGEE_DEFAULT_CONFIG_RESOURCE
                    );
            BroadcastConfig loadedConfig = configStore.load();

            Path langDir = dataDirectory.resolve("lang");
            translationService = new YamlTranslationService(langDir, true, logger);
            TranslationReloadResult translationResult = translationService.reload();
            if (translationResult.hasErrors()) {
                logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                        + " invalid external file(s); built-in defaults remain active.");
            }

            statusProvider = new BungeeServerStatusProvider(proxyServer);
            @SuppressWarnings("deprecation") // No other API reports the supported Minecraft versions
            String minecraftVersions = proxyServer.getGameVersion();
            BungeeMotdPlaceholderResolver motdResolver = new BungeeMotdPlaceholderResolver(
                    new CorePlaceholderResolver(BungeeMotdPlaceholderResolver.versionRange(minecraftVersions), proxyServer.getName())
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
                    updateSources.create("bungeecord", null),
                    translationService,
                    scheduler,
                    logger
            );
            defaultAdminService.onConfigChanged(this::applyOptionalServices);
            adminService = defaultAdminService;

            controlPanelController = new ControlPanelController(adminService, translationService, true);
            panelSessionManager = new TextControlPanelSessionManager(
                    clock,
                    TextControlPanelSessionManager.DEFAULT_SESSION_TIMEOUT,
                    TextControlPanelSessionManager.DEFAULT_TEXT_INPUT_TIMEOUT
            );
            chatControlPanel = new BungeeChatControlPanel(
                    proxyServer,
                    controlPanelController,
                    panelSessionManager,
                    translationService,
                    logger
            );
            String proxyName = proxyServer.getName() != null && !proxyServer.getName().isBlank()
                    ? proxyServer.getName()
                    : "BungeeCord";
            commandRouter = new BlbxCommandRouter(
                    adminService,
                    translationService,
                    controlPanelController,
                    chatControlPanel,
                    proxyName
            );

            PluginManager pluginManager = proxyServer.getPluginManager();
            if (pluginManager == null) {
                throw new IllegalStateException("BungeeCord PluginManager is unavailable.");
            }
            updateNoticeListener = new UpdateNoticeListener(updateNotifier);
            pluginManager.registerListener(plugin, chatControlPanel);
            pluginManager.registerListener(plugin, updateNoticeListener);
            listenerRegistered = true;

            commandAdapter = new BungeeCommandAdapter(commandRouter, chatControlPanel, logger);
            pluginManager.registerCommand(plugin, commandAdapter);
            commandsRegistered = true;

            sessionPurgeTask = scheduler.scheduleProxyPeriodic(
                    panelSessionManager::purgeExpired,
                    SESSION_PURGE_INTERVAL,
                    SESSION_PURGE_INTERVAL
            );

            operational.set(true);
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            proxyName,
                            proxyServer.getVersion(),
                            adminService.activeLocale(),
                            translationResult.hasErrors(),
                            loadedConfig.broadcastEnabled(),
                            statusProvider.detectedServerPort(),
                            null
                    )),
                    false
            );

            applyOptionalServices(loadedConfig);
            if (loadedConfig.broadcastEnabled()) {
                engine.startWithRetry(loadedConfig).whenComplete((ignored, error) -> {
                    if (error != null) {
                        logger.error("Automatic LAN multicast broadcast failed to start on BungeeCord.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            String proxyName = proxyServer.getName() != null ? proxyServer.getName() : "BungeeCord";
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartupFailure(pluginVersion, proxyName, exception.getMessage()),
                    true
            );
            logger.error("BetterLANBroadcasterX (BungeeCord) initialization stack trace:", exception);
            throw exception;
        }
    }

    public void shutdown() {
        if (!shutdownExecuted.compareAndSet(false, true)) {
            return;
        }
        String proxyName = proxyServer.getName() != null ? proxyServer.getName() : "BungeeCord";
        rollbackResources();
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(pluginVersion, proxyName),
                false
        );
    }

    private void applyOptionalServices(BroadcastConfig config) {
        metrics.setEnabled(config.metricsEnabled());
        updateNotifier.setEnabled(config.updateCheck());
    }

    public boolean isOperational() {
        return operational.get();
    }

    public BungeePlatformScheduler scheduler() {
        return scheduler;
    }

    public BlbxAdminService adminService() {
        return adminService;
    }

    public BungeeCommandAdapter commandAdapter() {
        return commandAdapter;
    }

    public BungeeChatControlPanel chatControlPanel() {
        return chatControlPanel;
    }

    public TextControlPanelSessionManager panelSessionManager() {
        return panelSessionManager;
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
                logger.warn("Error cancelling BungeeCord session purge task.", exception);
            } finally {
                sessionPurgeTask = null;
            }
        }

        if (chatControlPanel != null) {
            try {
                chatControlPanel.closeAllSessions();
            } catch (RuntimeException exception) {
                logger.warn("Error clearing BungeeCord chat Control Panel sessions.", exception);
            }
        }

        PluginManager pluginManager = proxyServer.getPluginManager();
        if (commandsRegistered && pluginManager != null && commandAdapter != null) {
            try {
                pluginManager.unregisterCommand(commandAdapter);
            } catch (RuntimeException exception) {
                logger.warn("Error unregistering BungeeCord commands during cleanup.", exception);
            } finally {
                commandsRegistered = false;
            }
        }

        if (listenerRegistered && pluginManager != null && chatControlPanel != null) {
            try {
                pluginManager.unregisterListener(chatControlPanel);
                pluginManager.unregisterListener(updateNoticeListener);
            } catch (RuntimeException exception) {
                logger.warn("Error unregistering BungeeCord listener during cleanup.", exception);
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
                logger.warn("Error closing multicast transport during BungeeCord cleanup.", exception);
            }
        }

        if (scheduler != null) {
            try {
                scheduler.close();
            } catch (RuntimeException exception) {
                logger.warn("Error closing BungeeCord scheduler during cleanup.", exception);
            } finally {
                scheduler = null;
            }
        }
    }
}
