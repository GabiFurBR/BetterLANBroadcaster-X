package com.betterlanbroadcasterx.core;

import java.util.List;

/**
 * Canonical project identity constants for BetterLANBroadcasterX (BLBX).
 */
public final class BlbxIdentity {

    public static final String NAME = "BetterLANBroadcasterX";
    public static final String ABBREVIATION = "BLBX";
    public static final String SLOGAN = "One broadcaster. Every platform.";

    public static final String PRIMARY_COMMAND = "blb";
    public static final List<String> COMMAND_ALIASES = List.of("blbx", "betterlanbroadcaster");
    public static final String ADMIN_PERMISSION = "betterlanbroadcasterx.admin";

    public static final String PLACEHOLDER_ONLINE = "{online}";
    public static final String PLACEHOLDER_MAX = "{max}";
    public static final String PLACEHOLDER_VERSION = "{version}";
    public static final String PLACEHOLDER_SERVER = "{server}";

    private BlbxIdentity() {
    }
}
