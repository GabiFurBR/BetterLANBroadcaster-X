package com.betterlanbroadcasterx.core.protocol;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Fixed wire constants for Minecraft's native IPv4 LAN server discovery protocol.
 *
 * <p>These values preserve full wire compatibility with vanilla Minecraft clients and the
 * original BetterLANBroadcaster implementation.</p>
 */
public final class LanDiscoveryProtocol {

    /** Fixed IPv4 multicast group used by Minecraft LAN discovery. */
    public static final String DEFAULT_MULTICAST_ADDRESS = "224.0.2.60";

    /**
     * IPv6 multicast group where Forge and NeoForge clients listen, instead of the IPv4 one, on computers with IPv6.
     * The port and the payload are the same.
     */
    public static final String IPV6_MULTICAST_ADDRESS = "ff75:230::60";

    /** Fixed UDP destination port used by Minecraft LAN discovery. */
    public static final int DEFAULT_MULTICAST_PORT = 4445;

    /** Link-local multicast TTL limiting discovery packets to the local network segment. */
    public static final int DEFAULT_TTL = 1;

    /** Default interval between announcements, matching Minecraft's native LanServerPinger cadence. */
    public static final long DEFAULT_INTERVAL_MS = 1_500L;

    public static final long MIN_INTERVAL_MS = 50L;
    public static final long MAX_INTERVAL_MS = 86_400_000L;

    public static final int MIN_PORT = 1;
    public static final int MAX_PORT = 65_535;

    public static final int MIN_TTL = 1;
    public static final int MAX_TTL = 255;

    /** Wire encoding required by Minecraft LAN discovery payloads. */
    public static final Charset CHARSET = StandardCharsets.UTF_8;

    public static final String MOTD_OPEN = "[MOTD]";
    public static final String MOTD_CLOSE = "[/MOTD]";
    public static final String AD_OPEN = "[AD]";
    public static final String AD_CLOSE = "[/AD]";

    /**
     * Conservative UDP payload byte budget to stay safely under standard Ethernet MTU
     * and avoid IPv4 datagram fragmentation.
     */
    public static final int DEFAULT_MAX_PACKET_BYTES = 1_400;

    private LanDiscoveryProtocol() {
    }
}
