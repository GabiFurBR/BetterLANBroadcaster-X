package com.betterlanbroadcasterx.modded.mixin;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "Open to LAN" menu of Minecraft 26.2. The button goes between the port and the options for other players.
 */
@Pseudo
@Mixin(targets = "net.minecraft.client.gui.screens.MultiplayerOptionsScreen")
abstract class MultiplayerOptionsScreenMixin {

    @Inject(
            method = "init",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/gui/screens/MultiplayerOptionsScreen;OTHER_PLAYERS_HEADER:Lnet/minecraft/network/chat/Component;"
            )
    )
    private void blbx$addButton(CallbackInfo callback, @Local(ordinal = 0) LinearLayout content) {
        LanWorldClient.addButton((Screen) (Object) this, 200, content::addChild);
    }
}
