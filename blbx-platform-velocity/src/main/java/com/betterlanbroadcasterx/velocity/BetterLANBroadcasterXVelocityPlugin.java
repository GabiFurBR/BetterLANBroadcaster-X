package com.betterlanbroadcasterx.velocity;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.velocity.platform.VelocityBlbxLogger;
import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.bstats.velocity.Metrics;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Official Velocity proxy entrypoint for BetterLANBroadcasterX (BLBX).
 *
 * <p>Metadata is compiled into {@code velocity-plugin.json} by Velocity's official annotation
 * processor. All lifecycle work is delegated to {@link VelocityPluginRuntime}.</p>
 */
@Plugin(
        id = VelocityBuildMetadata.PLUGIN_ID,
        name = VelocityBuildMetadata.PLUGIN_NAME,
        version = VelocityBuildMetadata.VERSION,
        description = VelocityBuildMetadata.DESCRIPTION,
        authors = {"GabiFurBR", "myxxr"}
)
public final class BetterLANBroadcasterXVelocityPlugin {

    /** bStats service "BetterLANBroadcaster Velocity", in use since 1.1.1. */
    private static final int BSTATS_PLUGIN_ID = 34465;

    private final VelocityPluginRuntime runtime;
    private final BlbxLogger blbxLogger;

    @Inject
    public BetterLANBroadcasterXVelocityPlugin(
            ProxyServer proxyServer,
            Logger logger,
            @DataDirectory Path dataDirectory,
            Metrics.Factory metricsFactory
    ) {
        this.blbxLogger = new VelocityBlbxLogger(logger);
        this.runtime = new VelocityPluginRuntime(
                this,
                proxyServer,
                dataDirectory,
                VelocityBuildMetadata.VERSION,
                this.blbxLogger,
                () -> metricsFactory.make(this, BSTATS_PLUGIN_ID)::shutdown
        );
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        try {
            runtime.startup();
        } catch (IOException | RuntimeException exception) {
            blbxLogger.error("BetterLANBroadcasterX could not start on Velocity and remains inactive.", exception);
        }
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        runtime.shutdown();
    }

    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent event) {
        if (event.getPreviousServer() == null) {
            runtime.onPlayerJoin(event.getPlayer());
        }
    }

    public VelocityPluginRuntime runtime() {
        return runtime;
    }
}
