package com.betterlanbroadcasterx.bungee.command;

import com.betterlanbroadcasterx.core.command.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.ProxiedPlayer;

import java.util.Objects;

/**
 * Adapts a BungeeCord/Waterfall {@link net.md_5.bungee.api.CommandSender} to the core contract.
 */
public final class BungeeCommandSender implements CommandSender {

    private final net.md_5.bungee.api.CommandSender delegate;

    public BungeeCommandSender(net.md_5.bungee.api.CommandSender delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
    }

    public net.md_5.bungee.api.CommandSender bungeeSender() {
        return delegate;
    }

    @Override
    public String name() {
        return delegate.getName();
    }

    @Override
    public boolean isPlayer() {
        return delegate instanceof ProxiedPlayer;
    }

    @Override
    public boolean supportsGraphicalMenu() {
        return delegate instanceof ProxiedPlayer;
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
        delegate.sendMessage(TextComponent.fromLegacy(message));
    }
}
