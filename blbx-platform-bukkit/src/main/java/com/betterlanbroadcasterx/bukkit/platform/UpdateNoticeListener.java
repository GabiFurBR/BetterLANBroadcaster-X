package com.betterlanbroadcasterx.bukkit.platform;

import com.betterlanbroadcasterx.core.update.UpdateNotifier;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Objects;

/**
 * Tells administrators about an available update when they join.
 */
public final class UpdateNoticeListener implements Listener {

    private final UpdateNotifier updateNotifier;
    private final BukkitMessageDispatcher messageDispatcher;

    public UpdateNoticeListener(UpdateNotifier updateNotifier, BukkitMessageDispatcher messageDispatcher) {
        this.updateNotifier = Objects.requireNonNull(updateNotifier, "updateNotifier must not be null");
        this.messageDispatcher = Objects.requireNonNull(messageDispatcher, "messageDispatcher must not be null");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        updateNotifier.noticeFor(event.getPlayer()::hasPermission)
                .ifPresent(notice -> messageDispatcher.send(event.getPlayer(), notice));
    }
}
