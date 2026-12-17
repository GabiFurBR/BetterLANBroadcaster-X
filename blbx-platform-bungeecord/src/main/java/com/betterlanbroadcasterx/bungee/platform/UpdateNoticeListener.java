package com.betterlanbroadcasterx.bungee.platform;

import com.betterlanbroadcasterx.core.update.UpdateNotifier;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

import java.util.Objects;

/**
 * Tells administrators about an available update when they reach their first server.
 */
public final class UpdateNoticeListener implements Listener {

    private final UpdateNotifier updateNotifier;

    public UpdateNoticeListener(UpdateNotifier updateNotifier) {
        this.updateNotifier = Objects.requireNonNull(updateNotifier, "updateNotifier must not be null");
    }

    @EventHandler
    public void onServerSwitch(ServerSwitchEvent event) {
        if (event.getFrom() == null) {
            updateNotifier.noticeFor(event.getPlayer()::hasPermission)
                    .ifPresent(notice -> event.getPlayer().sendMessage(TextComponent.fromLegacy(notice)));
        }
    }
}
