package com.betterlanbroadcasterx.sponge;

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
import com.betterlanbroadcasterx.sponge.command.SpongeCommandAdapter;
import com.betterlanbroadcasterx.sponge.panel.SpongeChatControlPanel;
import com.betterlanbroadcasterx.sponge.platform.SpongeMotdPlaceholderResolver;
import com.betterlanbroadcasterx.sponge.platform.SpongeServerStatusProvider;
import com.betterlanbroadcasterx.sponge.scheduler.SpongePlatformScheduler;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.spongepowered.api.Game;
import org.spongepowered.api.Server;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;
import org.spongepowered.api.scheduler.Task;
import org.spongepowered.plugin.PluginContainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Dependency-injectable lifecycle coordinator for the SpongeAPI 10 adapter.
 */
public final class SpongePluginRuntime {

    public static final String SPONGE_DEFAULT_CONFIG_RESOURCE = "/sponge-default-config.yml";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;
    private static final LegacyComponentSerializer CLICKABLE_LINKS =
            LegacyComponentSerializer.builder().extractUrls().build();

    private final PluginContainer pluginContainer;
    private final Game game;
    private final Path dataDirectory;
    private final String pluginVersion;
    private final BlbxLogger logger;
    private final NetworkInterfaceProvider interfaceProvider;
    private final MulticastTransport transport;
    private final Clock clock;
    private final ConfigStore customConfigStore;
    private final UpdateSource.Factory updateSources;
    private final MetricsToggle metrics;
    private final Supplier<Task.Builder> taskBuilderSupplier;

    private final AtomicBoolean operational = new AtomicBoolean(false);
    private final AtomicBoolean shutdownExecuted = new AtomicBoolean(false);

    private SpongePlatformScheduler scheduler;
    private ConfigStore configStore;
    private YamlTranslationService translationService;
    private SpongeServerStatusProvider statusProvider;
    private LanBroadcastEngine engine;
    private BlbxAdminService adminService;
    private UpdateNotifier updateNotifier;
    private ControlPanelController controlPanelController;
    private TextControlPanelSessionManager panelSessionManager;
    private SpongeChatControlPanel chatControlPanel;
    private BlbxCommandRouter commandRouter;
    private SpongeCommandAdapter commandAdapter;
    private ScheduledTaskHandle sessionPurgeTask;

    /**
     * @param metricsStarter starts a bStats session and returns the action that stops it
     */
    public SpongePluginRuntime(
            PluginContainer pluginContainer,
            Game game,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter
    ) {
        this(
                pluginContainer,
                game,
                dataDirectory,
                pluginVersion,
                logger,
                metricsStarter,
                new JvmNetworkInterfaceProvider(logger),
                new NioDatagramMulticastTransport(logger),
                Clock.systemUTC(),
                null,
                Task::builder,
                ModrinthUpdateSource::new
        );
    }

    SpongePluginRuntime(
            PluginContainer pluginContainer,
            Game game,
            Path dataDirectory,
            String pluginVersion,
            BlbxLogger logger,
            Supplier<Runnable> metricsStarter,
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            Clock clock,
            ConfigStore customConfigStore,
            Supplier<Task.Builder> taskBuilderSupplier,
            UpdateSource.Factory updateSources
    ) {
        this.pluginContainer = Objects.requireNonNull(pluginContainer, "pluginContainer must not be null");
        this.game = Objects.requireNonNull(game, "game must not be null");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory must not be null");
        this.pluginVersion = Objects.requireNonNull(pluginVersion, "pluginVersion must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.customConfigStore = customConfigStore;
        this.updateSources = Objects.requireNonNull(updateSources, "updateSources must not be null");
        this.metrics = new MetricsToggle(metricsStarter, logger);
        this.taskBuilderSupplier = Objects.requireNonNull(taskBuilderSupplier, "taskBuilderSupplier must not be null");
    }

    /**
     * Initializes config, i18n, admin services, Control Panel, and command adapter.
     * Safe to invoke before or during {@code RegisterCommandEvent} and {@code StartedEngineEvent<Server>}.
     */
    public void startup(Server server) throws IOException {
        Objects.requireNonNull(server, "server must not be null");
        if (operational.get()) {
            statusProvider.refreshFromServer(server);
            return;
        }
        shutdownExecuted.set(false);
        try {
            Files.createDirectories(dataDirectory);

            scheduler = new SpongePlatformScheduler(
                    pluginContainer,
                    game.asyncScheduler(),
                    taskBuilderSupplier,
                    logger
            );

            configStore = customConfigStore != null
                    ? customConfigStore
                    : new YamlConfigStore(
                            dataDirectory.resolve("config.yml"),
                            scheduler::runAsync,
                            SPONGE_DEFAULT_CONFIG_RESOURCE
                    );
            BroadcastConfig loadedConfig = configStore.load();

            Path langDir = dataDirectory.resolve("lang");
            translationService = new YamlTranslationService(langDir, true, logger);
            TranslationReloadResult translationResult = translationService.reload();
            if (translationResult.hasErrors()) {
                logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                        + " invalid external file(s); built-in defaults remain active.");
            }

            statusProvider = new SpongeServerStatusProvider(server);
            SpongeMotdPlaceholderResolver motdResolver = new SpongeMotdPlaceholderResolver(
                    new CorePlaceholderResolver(minecraftVersion(), "Sponge"),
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
                    updateSources.create("sponge", minecraftVersion()),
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
            String platformDesc = resolvePlatformDescription();
            chatControlPanel = new SpongeChatControlPanel(
                    platformDesc,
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
                    platformDesc
            );
            commandAdapter = new SpongeCommandAdapter(commandRouter, chatControlPanel, logger);

            sessionPurgeTask = scheduler.scheduleSpongePeriodic(
                    panelSessionManager::purgeExpired,
                    SESSION_PURGE_INTERVAL,
                    SESSION_PURGE_INTERVAL
            );

            operational.set(true);
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                            pluginVersion,
                            "Sponge",
                            platformDesc,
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
                        logger.error("Automatic LAN multicast broadcast failed to start on Sponge.", error);
                    }
                });
            }
        } catch (IOException | RuntimeException exception) {
            rollbackResources();
            TerminalBannerRenderer.emit(
                    logger,
                    new TerminalBannerRenderer().renderStartupFailure(pluginVersion, "Sponge", exception.getMessage()),
                    true
            );
            logger.error("BetterLANBroadcasterX (Sponge) initialization stack trace:", exception);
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
                new TerminalBannerRenderer().renderShutdown(pluginVersion, "Sponge"),
                false
        );
    }

    public void onPlayerJoin(ServerPlayer player) {
        if (statusProvider != null) {
            statusProvider.onPlayerJoin();
        }
        if (updateNotifier != null) {
            updateNotifier.noticeFor(player::hasPermission)
                    .ifPresent(notice -> player.sendMessage(CLICKABLE_LINKS.deserialize(notice)));
        }
    }

    public void onPlayerDisconnect(UUID playerUuid) {
        if (statusProvider != null) {
            statusProvider.onPlayerDisconnect();
        }
        if (chatControlPanel != null && playerUuid != null) {
            chatControlPanel.onPlayerDisconnect(playerUuid);
        }
    }

    private void applyOptionalServices(BroadcastConfig config) {
        metrics.setEnabled(config.metricsEnabled());
        updateNotifier.setEnabled(config.updateCheck());
    }

    public boolean isOperational() {
        return operational.get();
    }

    public SpongePlatformScheduler scheduler() {
        return scheduler;
    }

    public BlbxAdminService adminService() {
        return adminService;
    }

    public BlbxCommandRouter commandRouter() {
        return commandRouter;
    }

    public SpongeCommandAdapter commandAdapter() {
        return commandAdapter;
    }

    public SpongeChatControlPanel chatControlPanel() {
        return chatControlPanel;
    }

    public TextControlPanelSessionManager panelSessionManager() {
        return panelSessionManager;
    }

    private String resolvePlatformDescription() {
        String minecraftVersion = minecraftVersion();
        return minecraftVersion != null ? "Sponge (MC " + minecraftVersion + ")" : "Sponge";
    }

    private String minecraftVersion() {
        try {
            if (game.platform() != null && game.platform().minecraftVersion() != null) {
                return game.platform().minecraftVersion().name();
            }
        } catch (RuntimeException ignored) {
            // Platform metadata is unavailable in mocks.
        }
        return null;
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
                logger.warn("Error cancelling Sponge session purge task.", exception);
            } finally {
                sessionPurgeTask = null;
            }
        }

        if (chatControlPanel != null) {
            try {
                chatControlPanel.closeAllSessions();
            } catch (RuntimeException exception) {
                logger.warn("Error clearing Sponge chat Control Panel sessions.", exception);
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
                logger.warn("Error closing multicast transport during Sponge cleanup.", exception);
            }
        }

        if (scheduler != null) {
            try {
                scheduler.close();
            } catch (RuntimeException exception) {
                logger.warn("Error closing Sponge scheduler during cleanup.", exception);
            } finally {
                scheduler = null;
            }
        }
    }
}
