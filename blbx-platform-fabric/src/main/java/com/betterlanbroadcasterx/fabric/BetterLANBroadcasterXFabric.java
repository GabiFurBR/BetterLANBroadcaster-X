package com.betterlanbroadcasterx.fabric;

import com.betterlanbroadcasterx.modded.ModLifecycle;
import com.betterlanbroadcasterx.modded.ModPlatform;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Fabric entry point of dedicated servers.
 */
public final class BetterLANBroadcasterXFabric implements DedicatedServerModInitializer {

    private static final String MOD_ID = "betterlanbroadcasterx";

    @Override
    public void onInitializeServer() {
        ModLifecycle lifecycle = new ModLifecycle(platform());

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, context, selection) -> lifecycle.registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(lifecycle::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> lifecycle.onServerStopping());
        ServerPlayConnectionEvents.JOIN.register(
                (connection, sender, server) -> lifecycle.onPlayerJoin(connection.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (connection, server) -> lifecycle.onPlayerDisconnect(connection.getPlayer()));
    }

    static ModPlatform platform() {
        FabricLoader loader = FabricLoader.getInstance();
        return new ModPlatform(
                "Fabric",
                "fabric",
                loader.getConfigDir().resolve(MOD_ID),
                loader.getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString()
        );
    }
}
