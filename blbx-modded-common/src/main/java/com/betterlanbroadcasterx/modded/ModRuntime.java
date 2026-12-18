package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.i18n.TranslationReloadResult;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager;
import com.betterlanbroadcasterx.core.network.JvmNetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.network.NioDatagramMulticastTransport;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;
import com.betterlanbroadcasterx.core.ui.TerminalBannerRenderer;
import com.betterlanbroadcasterx.core.update.ModrinthUpdateSource;
import com.betterlanbroadcasterx.core.update.UpdateNotifier;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Runs BLBX on one dedicated server, from the moment it accepts connections until it stops.
 */
final class ModRuntime {

    private static final String DEFAULT_CONFIG_RESOURCE = "/modded-default-config.yml";
    private static final Duration SESSION_PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final long SHUTDOWN_WAIT_SECONDS = 3L;

    private final ModPlatform platform;
    private final BlbxLogger logger;
    private final DefaultBlbxScheduler scheduler;
    private final LanBroadcastEngine engine;
    private final UpdateNotifier updateNotifier;
    private final ModChatControlPanel controlPanel;
    private final BlbxCommandRouter router;

    private ModRuntime(
            ModPlatform platform,
            BlbxLogger logger,
            DefaultBlbxScheduler scheduler,
            LanBroadcastEngine engine,
            UpdateNotifier updateNotifier,
            ModChatControlPanel controlPanel,
            BlbxCommandRouter router
    ) {
        this.platform = platform;
        this.logger = logger;
        this.scheduler = scheduler;
        this.engine = engine;
        this.updateNotifier = updateNotifier;
        this.controlPanel = controlPanel;
        this.router = router;
    }

    /**
     * Must be called after the server is listening, otherwise its port is still unknown.
     */
    static ModRuntime start(ModPlatform platform, MinecraftServer server, BlbxLogger logger) throws IOException {
        DefaultBlbxScheduler scheduler = new DefaultBlbxScheduler("BLBX-" + platform.displayName() + "-Worker");
        try {
            return start(platform, server, logger, scheduler);
        } catch (IOException | RuntimeException exception) {
            scheduler.close();
            throw exception;
        }
    }

    private static ModRuntime start(
            ModPlatform platform,
            MinecraftServer server,
            BlbxLogger logger,
            DefaultBlbxScheduler scheduler
    ) throws IOException {
        Files.createDirectories(platform.configDirectory());
        YamlConfigStore configStore = new YamlConfigStore(
                platform.configDirectory().resolve("config.yml"),
                scheduler::runAsync,
                DEFAULT_CONFIG_RESOURCE
        );
        BroadcastConfig config = configStore.load();

        YamlTranslationService translations =
                new YamlTranslationService(platform.configDirectory().resolve("lang"), true, logger);
        TranslationReloadResult translationResult = translations.reload();
        if (translationResult.hasErrors()) {
            logger.warn("Loaded translations with " + translationResult.externalErrors().size()
                    + " invalid external file(s); built-in defaults remain active.");
        }

        JvmNetworkInterfaceProvider interfaceProvider = new JvmNetworkInterfaceProvider(logger);
        NetworkInterfaceSelector interfaceSelector = new NetworkInterfaceSelector();
        ModServerStatusProvider statusProvider = new ModServerStatusProvider(server);
        String minecraftVersion = SharedConstants.getCurrentVersion().name();
        CorePlaceholderResolver placeholders =
                new CorePlaceholderResolver(minecraftVersion, platform.displayName());
        LanBroadcastEngine engine = new LanBroadcastEngine(
                new LanPacketCodec(),
                interfaceProvider,
                interfaceSelector,
                new NioDatagramMulticastTransport(logger),
                statusProvider,
                (template, context) ->
                        LegacyColorFormatter.translateAmpersandCodes(placeholders.resolve(template, context)),
                scheduler,
                false,
                logger,
                System::nanoTime,
                System::currentTimeMillis,
                LanBroadcastEngine.DEFAULT_RECOVERY_THROTTLE_NANOS,
                LanBroadcastEngine.DEFAULT_FAILURE_LOG_THROTTLE_NANOS,
                LanBroadcastEngine.DEFAULT_DEBUG_LOG_THROTTLE_NANOS
        );

        DefaultBlbxAdminService adminService = new DefaultBlbxAdminService(
                engine,
                configStore,
                interfaceProvider,
                interfaceSelector,
                translations,
                logger,
                scheduler::runAsync,
                config,
                platform.modVersion()
        );
        UpdateNotifier updateNotifier = new UpdateNotifier(
                platform.modVersion(),
                new ModrinthUpdateSource(platform.modrinthLoader(), minecraftVersion),
                translations,
                scheduler,
                logger
        );
        adminService.onConfigChanged(changed -> updateNotifier.setEnabled(changed.updateCheck()));

        String description = platform.displayName() + " (MC " + minecraftVersion + ")";
        ControlPanelController controller = new ControlPanelController(adminService, translations);
        TextControlPanelSessionManager sessions = new TextControlPanelSessionManager();
        ModChatControlPanel controlPanel =
                new ModChatControlPanel(description, controller, sessions, translations, server, logger);
        BlbxCommandRouter router =
                new BlbxCommandRouter(adminService, translations, controller, controlPanel, description);
        scheduler.scheduleAtFixedRate(sessions::purgeExpired, SESSION_PURGE_INTERVAL, SESSION_PURGE_INTERVAL);

        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderStartup(TerminalBannerRenderer.StartupBannerInfo.of(
                        platform.modVersion(),
                        platform.displayName(),
                        description,
                        adminService.activeLocale(),
                        translationResult.hasErrors(),
                        config.broadcastEnabled(),
                        statusProvider.detectedServerPort(),
                        null
                )),
                false
        );

        updateNotifier.setEnabled(config.updateCheck());
        if (config.broadcastEnabled()) {
            engine.startWithRetry(config).whenComplete((ignored, error) -> {
                if (error != null) {
                    logger.error("Automatic LAN multicast broadcast failed to start.", error);
                }
            });
        }
        return new ModRuntime(platform, logger, scheduler, engine, updateNotifier, controlPanel, router);
    }

    void stop() {
        updateNotifier.setEnabled(false);
        controlPanel.closeAllSessions();
        try {
            engine.shutdown().get(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            logger.warn("Error shutting down the LAN broadcaster.", exception);
        } finally {
            scheduler.close();
        }
        TerminalBannerRenderer.emit(
                logger,
                new TerminalBannerRenderer().renderShutdown(platform.modVersion(), platform.displayName()),
                false
        );
    }

    /**
     * The router answers everyone who is not an administrator with a permission error.
     */
    void execute(ModCommandSender sender, String label, String[] arguments) {
        if (isPanelAction(sender, arguments)) {
            controlPanel.handleAction(sender, label, panelArguments(arguments));
            return;
        }
        router.execute(CommandContext.of(sender, label, arguments)).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /" + label + " for " + sender.name() + ".", error);
            }
        });
    }

    void onPlayerJoin(ServerPlayer player) {
        updateNotifier.noticeFor(permission -> ModCommandSender.isAdmin(player.permissions()))
                .ifPresent(notice -> player.sendSystemMessage(ModText.withLink(notice)));
    }

    void onPlayerDisconnect(UUID playerId) {
        controlPanel.onPlayerDisconnect(playerId);
    }

    private static boolean isPanelAction(ModCommandSender sender, String[] arguments) {
        return arguments.length >= 2 && "menu".equalsIgnoreCase(arguments[0])
                && sender.hasPermission(BlbxIdentity.ADMIN_PERMISSION);
    }

    private static String[] panelArguments(String[] arguments) {
        return Arrays.copyOfRange(arguments, 1, arguments.length);
    }
}
