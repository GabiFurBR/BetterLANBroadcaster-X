package com.betterlanbroadcasterx.core.protocol;

/**
 * Immutable representation of a Minecraft LAN discovery announcement packet.
 *
 * @param motd advertised server MOTD text (never {@code null})
 * @param port advertised TCP server port in range {@code 1..65535}
 */
public record LanBroadcastPacket(String motd, int port) {

    public LanBroadcastPacket {
        if (motd == null) {
            throw new ProtocolException("Packet MOTD must not be null.");
        }
        if (port < LanDiscoveryProtocol.MIN_PORT || port > LanDiscoveryProtocol.MAX_PORT) {
            throw new ProtocolException(
                    "Advertised port must be between "
                            + LanDiscoveryProtocol.MIN_PORT
                            + " and "
                            + LanDiscoveryProtocol.MAX_PORT
                            + ", got: "
                            + port
            );
        }
    }
}
