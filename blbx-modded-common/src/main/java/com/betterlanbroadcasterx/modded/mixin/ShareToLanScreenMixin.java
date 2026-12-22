package com.betterlanbroadcasterx.modded.mixin;

import com.betterlanbroadcasterx.modded.LanWorldClient;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "Open to LAN" menu of Minecraft 26.1.
 *
 * <p>This menu is built again when the player returns from the BLBX options, which would discard what was already
 * chosen in it.</p>
 */
@Pseudo
@Mixin(ShareToLanScreen.class)
abstract class ShareToLanScreenMixin extends Screen {

    @Shadow
    private GameType gameMode;

    @Shadow
    private boolean commands;

    // Null until the menu is built for the first time.
    @Shadow
    private EditBox portEdit;

    @Unique
    private String blbx$typedPort = "";

    private ShareToLanScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void blbx$rememberPort(CallbackInfo callback) {
        blbx$typedPort = portEdit == null ? "" : portEdit.getValue();
    }

    @ModifyExpressionValue(
            method = "init",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/server/IntegratedServer;getDefaultGameType()Lnet/minecraft/world/level/GameType;"
            )
    )
    private GameType blbx$keepGameMode(GameType worldGameMode) {
        return portEdit == null ? worldGameMode : gameMode;
    }

    @ModifyExpressionValue(
            method = "init",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/storage/WorldData;isAllowCommands()Z"
            )
    )
    private boolean blbx$keepCommands(boolean worldCommands) {
        return portEdit == null ? worldCommands : commands;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void blbx$addButton(CallbackInfo callback) {
        if (!blbx$typedPort.isEmpty()) {
            portEdit.setValue(blbx$typedPort);
        }
        LanWorldClient.addButton(this, 200, button -> {
            button.setPosition(width / 2 - 100, 186);
            addRenderableWidget(button);
        });
    }
}
