package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;

/**
 * Entry point shared by every mod loader: each loader only forwards its events to this class.
 *
 * <p>Nothing here may stop the server from starting, not even a Minecraft version that changed the code BLBX
 * relies on. That is why {@link LinkageError} is handled too.</p>
 */
public final class ModLifecycle {

    private final ModPlatform platform;
    private final BlbxLogger logger = new ModLogger(LoggerFactory.getLogger("BetterLANBroadcasterX"));
    private volatile ModRuntime runtime;

    public ModLifecycle(ModPlatform platform) {
        this.platform = Objects.requireNonNull(platform, "platform must not be null");
    }

    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        try {
            ModCommands.register(dispatcher, () -> runtime);
        } catch (RuntimeException | LinkageError exception) {
            logger.error("The /blb command is unavailable on this Minecraft version. Broadcasting still works.", exception);
        }
    }

    public void onServerStarted(MinecraftServer server) {
        try {
            runtime = ModRuntime.start(platform, server, logger);
        } catch (IOException | RuntimeException | LinkageError exception) {
            logger.error("BetterLANBroadcasterX could not start and remains inactive.", exception);
        }
    }

    public void onServerStopping() {
        ModRuntime stopping = runtime;
        runtime = null;
        if (stopping != null) {
            stopping.stop();
        }
    }

    public void onPlayerJoin(ServerPlayer player) {
        ModRuntime active = runtime;
        if (active != null) {
            active.onPlayerJoin(player);
        }
    }

    public void onPlayerDisconnect(ServerPlayer player) {
        ModRuntime active = runtime;
        if (active != null) {
            active.onPlayerDisconnect(player.getUUID());
        }
    }
}
