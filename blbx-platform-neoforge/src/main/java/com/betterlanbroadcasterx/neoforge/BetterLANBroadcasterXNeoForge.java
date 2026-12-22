package com.betterlanbroadcasterx.neoforge;

import com.betterlanbroadcasterx.modded.ModLifecycle;
import com.betterlanbroadcasterx.modded.ModPlatform;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * NeoForge entry point of dedicated servers.
 */
@Mod(value = BetterLANBroadcasterXNeoForge.MOD_ID, dist = Dist.DEDICATED_SERVER)
public final class BetterLANBroadcasterXNeoForge {

    static final String MOD_ID = "betterlanbroadcasterx";

    public BetterLANBroadcasterXNeoForge(ModContainer container) {
        ModLifecycle lifecycle = new ModLifecycle(platform(container));

        IEventBus events = NeoForge.EVENT_BUS;
        events.addListener(RegisterCommandsEvent.class, event -> lifecycle.registerCommands(event.getDispatcher()));
        events.addListener(ServerStartedEvent.class, event -> lifecycle.onServerStarted(event.getServer()));
        events.addListener(ServerStoppingEvent.class, event -> lifecycle.onServerStopping());
        events.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                lifecycle.onPlayerJoin(player);
            }
        });
        events.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                lifecycle.onPlayerDisconnect(player);
            }
        });
    }

    static ModPlatform platform(ModContainer container) {
        return new ModPlatform(
                "NeoForge",
                "neoforge",
                FMLPaths.CONFIGDIR.get().resolve(MOD_ID),
                container.getModInfo().getVersion().toString()
        );
    }
}
