package com.betterlanbroadcasterx.sponge;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.sponge.command.SpongeCommandAdapter;
import com.betterlanbroadcasterx.sponge.platform.SpongeBlbxLogger;
import com.google.inject.Inject;
import org.apache.logging.log4j.Logger;
import org.bstats.sponge.Metrics;
import org.spongepowered.api.Game;
import org.spongepowered.api.Server;
import org.spongepowered.api.command.Command;
import org.spongepowered.api.command.CommandCause;
import org.spongepowered.api.command.CommandCompletion;
import org.spongepowered.api.command.CommandResult;
import org.spongepowered.api.command.parameter.ArgumentReader;
import org.spongepowered.api.config.ConfigDir;
import org.spongepowered.api.event.Listener;
import org.spongepowered.api.event.lifecycle.RegisterCommandEvent;
import org.spongepowered.api.event.lifecycle.StartedEngineEvent;
import org.spongepowered.api.event.lifecycle.StoppingEngineEvent;
import org.spongepowered.api.event.network.ServerSideConnectionEvent;
import org.spongepowered.plugin.PluginContainer;
import org.spongepowered.plugin.builtin.jvm.Plugin;

import net.kyori.adventure.text.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Official SpongeAPI 10 entrypoint for BetterLANBroadcasterX (BLBX).
 *
 * <p>Uses a lightweight delegating {@link Command.Raw} wrapper registered during
 * {@link RegisterCommandEvent} so commands bind properly regardless of whether Sponge fires
 * command registration before or after {@link StartedEngineEvent}.</p>
 */
@Plugin("betterlanbroadcasterx")
public final class BetterLANBroadcasterXSpongePlugin {

    /** bStats service "BetterLANBroadcasterX for Sponge". */
    private static final int BSTATS_PLUGIN_ID = 36143;

    private final PluginContainer pluginContainer;
    private final BlbxLogger blbxLogger;
    private final SpongePluginRuntime runtime;

    @Inject
    public BetterLANBroadcasterXSpongePlugin(
            PluginContainer pluginContainer,
            Logger logger,
            @ConfigDir(sharedRoot = false) Path configDirectory,
            Game game,
            Metrics.Factory metricsFactory
    ) {
        this.pluginContainer = pluginContainer;
        this.blbxLogger = new SpongeBlbxLogger(logger);
        String version = pluginContainer.metadata().version().toString();
        this.runtime = new SpongePluginRuntime(
                pluginContainer,
                game,
                configDirectory,
                version,
                this.blbxLogger,
                () -> startMetrics(metricsFactory)
        );
    }

    /**
     * bStats normally starts by itself while plugins are constructed, before {@code config.yml} is read.
     * Creating it later and starting it by hand lets {@code metrics-enabled} decide.
     */
    private static Runnable startMetrics(Metrics.Factory factory) {
        Metrics metrics = factory.make(BSTATS_PLUGIN_ID);
        metrics.startup(null);
        return metrics::shutdown;
    }

    @Listener
    public void onRegisterCommands(RegisterCommandEvent<Command.Raw> event) {
        event.register(
                pluginContainer,
                new DelegatingSpongeCommand(),
                BlbxIdentity.PRIMARY_COMMAND,
                BlbxIdentity.COMMAND_ALIASES.toArray(String[]::new)
        );
    }

    /** The server port is only known after the server has started, so earlier events would read it as 0. */
    @Listener
    public void onServerStarted(StartedEngineEvent<Server> event) {
        try {
            runtime.startup(event.engine());
        } catch (IOException | RuntimeException exception) {
            blbxLogger.error("BetterLANBroadcasterX (Sponge) failed to start and remains inactive.", exception);
        }
    }

    @Listener
    public void onServerStopping(StoppingEngineEvent<Server> event) {
        runtime.shutdown();
    }

    @Listener
    public void onPlayerJoin(ServerSideConnectionEvent.Join event) {
        runtime.onPlayerJoin(event.player());
    }

    @Listener
    public void onPlayerDisconnect(ServerSideConnectionEvent.Disconnect event) {
        runtime.onPlayerDisconnect(event.player().uniqueId());
    }

    public SpongePluginRuntime runtime() {
        return runtime;
    }

    private final class DelegatingSpongeCommand implements Command.Raw {
        @Override
        public CommandResult process(CommandCause cause, ArgumentReader.Mutable arguments) {
            SpongeCommandAdapter adapter = runtime.commandAdapter();
            if (adapter == null || !runtime.isOperational()) {
                cause.audience().sendMessage(Component.text("[BLBX] BetterLANBroadcasterX is not active."));
                return CommandResult.success();
            }
            return adapter.process(cause, arguments);
        }

        @Override
        public List<CommandCompletion> complete(CommandCause cause, ArgumentReader.Mutable arguments) {
            SpongeCommandAdapter adapter = runtime.commandAdapter();
            if (adapter == null || !runtime.isOperational()) {
                return List.of();
            }
            return adapter.complete(cause, arguments);
        }

        @Override
        public boolean canExecute(CommandCause cause) {
            return true;
        }

        @Override
        public Optional<Component> shortDescription(CommandCause cause) {
            return Optional.of(Component.text("BetterLANBroadcasterX administration command"));
        }

        @Override
        public Optional<Component> extendedDescription(CommandCause cause) {
            return Optional.of(Component.text("Manage LAN multicast discovery, interfaces, MOTD, and languages."));
        }

        @Override
        public Component usage(CommandCause cause) {
            return Component.text("/blb <help|menu|start|stop|status|reload|info|interfaces|doctor|setmotd|setport|setdelay|setinterface|debug>");
        }
    }
}
