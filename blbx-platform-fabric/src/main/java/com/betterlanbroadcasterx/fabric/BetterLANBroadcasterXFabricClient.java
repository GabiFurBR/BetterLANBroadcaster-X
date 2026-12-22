package com.betterlanbroadcasterx.fabric;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import net.fabricmc.api.ClientModInitializer;

/**
 * Fabric entry point of the game itself. It announces the worlds that the player opens to LAN.
 */
public final class BetterLANBroadcasterXFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        LanWorldClient.start(BetterLANBroadcasterXFabric.platform());
    }
}
