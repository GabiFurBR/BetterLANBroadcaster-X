package com.betterlanbroadcasterx.modded.mixin;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.server.LanServerPinger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.net.DatagramPacket;
import java.net.DatagramSocket;

/**
 * Lets BLBX announce the open world, and Minecraft only when BLBX cannot.
 */
@Mixin(LanServerPinger.class)
abstract class LanServerPingerMixin {

    @Shadow
    @Final
    private String serverAddress;

    @Shadow
    private boolean isRunning;

    @WrapWithCondition(
            method = "run",
            at = @At(value = "INVOKE", target = "Ljava/net/DatagramSocket;send(Ljava/net/DatagramPacket;)V")
    )
    private boolean blbx$leaveToMinecraft(DatagramSocket socket, DatagramPacket packet) {
        return !LanWorldClient.takesOver(this, serverAddress, packet.getAddress(), () -> isRunning);
    }

    @Inject(method = "interrupt", at = @At("TAIL"))
    private void blbx$stop(CallbackInfo callback) {
        LanWorldClient.stop(this);
    }
}
