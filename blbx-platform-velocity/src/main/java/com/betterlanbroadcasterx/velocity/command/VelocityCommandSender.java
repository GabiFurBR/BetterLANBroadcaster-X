package com.betterlanbroadcasterx.velocity.command;

import com.betterlanbroadcasterx.core.command.CommandSender;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Objects;

/**
 * Adapts a Velocity {@link CommandSource} to the platform-independent {@link CommandSender} contract.
 *
 * <p>Players support Velocity's textual/interactive chat Control Panel ({@link #supportsGraphicalMenu()}
 * returns {@code true} so {@code /blb menu} opens the chat panel through {@code ControlPanelOpener}),
 * whereas console senders use direct subcommands.</p>
 */
public final class VelocityCommandSender implements CommandSender {

    private final CommandSource delegate;

    public VelocityCommandSender(CommandSource delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
    }

    public CommandSource velocitySource() {
        return delegate;
    }

    @Override
    public String name() {
        if (delegate instanceof Player player) {
            return player.getUsername();
        }
        return "CONSOLE";
    }

    @Override
    public boolean isPlayer() {
        return delegate instanceof Player;
    }

    @Override
    public boolean supportsGraphicalMenu() {
        return delegate instanceof Player;
    }

    @Override
    public boolean hasPermission(String permission) {
        return delegate.hasPermission(permission);
    }

    @Override
    public void sendMessage(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        delegate.sendMessage(LegacyComponentSerializer.legacySection().deserialize(message));
    }
}
