package com.betterlanbroadcasterx.paper.command;

import com.betterlanbroadcasterx.core.command.CommandSender;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.util.Objects;

/**
 * Adapts a Bukkit/Paper {@link org.bukkit.command.CommandSender} to the core {@link CommandSender} contract.
 */
public final class PaperCommandSender implements CommandSender {

    private final org.bukkit.command.CommandSender delegate;
    private final PaperPlatformScheduler scheduler;

    public PaperCommandSender(org.bukkit.command.CommandSender delegate, PaperPlatformScheduler scheduler) {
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
        Component component = LegacyComponentSerializer.legacySection().deserialize(message);
        if (delegate instanceof Player player) {
            scheduler.runForPlayer(player, () -> player.sendMessage(component));
        } else {
            delegate.sendMessage(component);
        }
    }
}
