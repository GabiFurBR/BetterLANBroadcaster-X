package com.betterlanbroadcasterx.neoforge;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * NeoForge entry point of the game itself. It announces the worlds that the player opens to LAN.
 */
@Mod(value = BetterLANBroadcasterXNeoForge.MOD_ID, dist = Dist.CLIENT)
public final class BetterLANBroadcasterXNeoForgeClient {

    public BetterLANBroadcasterXNeoForgeClient(ModContainer container) {
        LanWorldClient.start(BetterLANBroadcasterXNeoForge.platform(container));
    }
}
