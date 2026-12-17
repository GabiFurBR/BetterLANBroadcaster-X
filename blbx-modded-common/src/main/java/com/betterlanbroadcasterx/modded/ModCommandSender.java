package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.CommandSender;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;

import java.util.Objects;

/**
 * Adapts a Minecraft {@link CommandSourceStack} to the core {@link CommandSender} contract.
 */
final class ModCommandSender implements CommandSender {

    private final CommandSourceStack source;

    ModCommandSender(CommandSourceStack source) {
        this.source = Objects.requireNonNull(source, "source must not be null");
    }

    /**
     * Mod loaders share no permission plugin API, so BLBX is restricted to operators (level 3 or higher).
     */
    static boolean isAdmin(PermissionSet permissions) {
        return permissions.hasPermission(Permissions.COMMANDS_ADMIN);
    }

    /**
     * Returns the player behind this sender, or {@code null} for the console.
     */
    ServerPlayer player() {
        return source.getPlayer();
    }

    @Override
    public String name() {
        return source.getTextName();
    }

    @Override
    public boolean isPlayer() {
        return source.isPlayer();
    }

    @Override
    public boolean hasPermission(String permission) {
        return BlbxIdentity.ADMIN_PERMISSION.equals(permission) && isAdmin(source.permissions());
    }

    /**
     * Safe to call from any thread: command results usually arrive from the BLBX worker.
     */
    @Override
    public void sendMessage(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        Component component = isPlayer()
                ? ModText.withLink(message)
                : Component.literal(BlbxPalette.stripLegacyFormatting(message));
        source.getServer().execute(() -> source.sendSystemMessage(component));
    }
}
