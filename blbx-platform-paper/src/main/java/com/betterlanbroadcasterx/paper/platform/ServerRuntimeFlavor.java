package com.betterlanbroadcasterx.paper.platform;

/**
 * Detected runtime server environment flavor.
 */
public enum ServerRuntimeFlavor {
    PAPER("Paper"),
    PURPUR("Purpur"),
    FOLIA_EXPERIMENTAL("Folia (Experimental)"),
    BUKKIT_COMPATIBLE("Bukkit-Compatible");

    private final String displayName;

    ServerRuntimeFlavor(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isFolia() {
        return this == FOLIA_EXPERIMENTAL;
    }
}
