package com.betterlanbroadcasterx.bukkit.command;

import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Objects;

/**
 * Adapts a standard Bukkit {@link org.bukkit.command.CommandSender} to the core {@link CommandSender} contract.
 */
public final class BukkitCommandSender implements CommandSender {

    private final org.bukkit.command.CommandSender delegate;
    private final BukkitPlatformScheduler scheduler;

    public BukkitCommandSender(org.bukkit.command.CommandSender delegate, BukkitPlatformScheduler scheduler) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
    }

    public org.bukkit.command.CommandSender bukkitSender() {
        return delegate;
    }

    @Override
    public String name() {
        return delegate.getName();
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
        if (delegate instanceof Player player) {
            scheduler.runForPlayer(player, () -> player.sendMessage(message));
        } else {
            delegate.sendMessage(message);
        }
    }
}
