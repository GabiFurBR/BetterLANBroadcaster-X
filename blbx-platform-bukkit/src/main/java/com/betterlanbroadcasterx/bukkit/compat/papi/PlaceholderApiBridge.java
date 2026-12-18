package com.betterlanbroadcasterx.bukkit.compat.papi;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

import java.util.function.UnaryOperator;

/**
 * The only class linked to PlaceholderAPI. Load it only when that plugin is enabled.
 */
public final class PlaceholderApiBridge implements UnaryOperator<String> {

    /**
     * The MOTD is announced to the whole network, so there is no player to resolve placeholders for.
     */
    @Override
    public String apply(String text) {
        return PlaceholderAPI.setPlaceholders((OfflinePlayer) null, text);
    }
}
