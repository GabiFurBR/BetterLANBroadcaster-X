package com.betterlanbroadcasterx.bukkit.platform;

/**
 * Detected runtime flavor across the unified Bukkit server ecosystem.
 */
public enum ServerRuntimeFlavor {
    FOLIA_EXPERIMENTAL("Folia (Experimental)", true),
    PURPUR("Purpur", false),
    PAPER("Paper", false),
    SPIGOT("Spigot", false),
    BUKKIT("Bukkit", false);

    private final String displayName;
    private final boolean folia;

    ServerRuntimeFlavor(String displayName, boolean folia) {
        this.displayName = displayName;
        this.folia = folia;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * Name shown to players, without support notes.
     */
    public String softwareName() {
        return folia ? "Folia" : displayName;
    }

    public boolean isFolia() {
        return folia;
    }

    public boolean isPaperBased() {
        return this == PAPER || this == PURPUR || this == FOLIA_EXPERIMENTAL;
    }
}
