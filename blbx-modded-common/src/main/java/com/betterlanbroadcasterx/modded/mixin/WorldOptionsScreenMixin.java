package com.betterlanbroadcasterx.modded.mixin;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "World Options" menu, which includes the LAN options since Minecraft 26.3. The button fills both columns.
 */
@Pseudo
@Mixin(targets = "net.minecraft.client.gui.screens.WorldOptionsScreen")
abstract class WorldOptionsScreenMixin {

    @Inject(method = "multiplayerOptions", at = @At("TAIL"))
    private void blbx$addButton(CallbackInfo callback, @Local GridLayout.RowHelper rows) {
        LanWorldClient.addButton((Screen) (Object) this, 308, button -> rows.addChild(button, 2));
    }
}
