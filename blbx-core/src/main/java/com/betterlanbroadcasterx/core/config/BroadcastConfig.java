package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;

import java.util.List;

/**
 * Immutable, validated configuration snapshot for BetterLANBroadcasterX.
 *
 * <p>Every instance is validated on construction so that runtime networking and scheduling components
 * can safely read configuration without defensive re-parsing or shared mutable state.</p>
 */
public record BroadcastConfig(
        boolean broadcastEnabled,
        long broadcastIntervalMs,
        int serverPort,
        String multicastAddress,
        int multicastPort,
        int ttl,
        String networkInterface,
        List<String> networkInterfaceExcludes,
        String motd,
        boolean debug,
        String language,
        boolean metricsEnabled,
        boolean updateCheck
) {

    public static final String DEFAULT_MOTD = "A Minecraft Server";
    public static final String DEFAULT_LANGUAGE = SupportedLocale.AUTO_CODE;

    public BroadcastConfig {
        ConfigValidator.validateIntervalMs(broadcastIntervalMs);
        ConfigValidator.validateServerPort(serverPort);
        multicastAddress = ConfigValidator.validateMulticastAddress(multicastAddress);
        ConfigValidator.validateMulticastPort(multicastPort);
        ConfigValidator.validateTtl(ttl);
        networkInterface = ConfigValidator.validateNetworkInterface(networkInterface);
        networkInterfaceExcludes = ConfigValidator.normalizeExcludes(networkInterfaceExcludes);
        ConfigValidator.validateMotd(motd);
        language = ConfigValidator.validateLanguage(language);
    }

    /**
     * Returns the safe default configuration preserving Minecraft LAN discovery protocol defaults.
     */
    public static BroadcastConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    /**
     * @return {@code true} when the advertised port should be auto-detected from the server platform
     */
    public boolean isAutoPort() {
        return serverPort == 0;
    }

    /**
     * @return {@code true} when network interfaces should be selected automatically
     */
    public boolean isAutoInterface() {
        return ConfigValidator.AUTO_VALUE.equalsIgnoreCase(networkInterface);
    }

    public static final class Builder {

        private boolean broadcastEnabled = true;
        private long broadcastIntervalMs = LanDiscoveryProtocol.DEFAULT_INTERVAL_MS;
        private int serverPort = 0;
        private String multicastAddress = LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS;
        private int multicastPort = LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT;
        private int ttl = LanDiscoveryProtocol.DEFAULT_TTL;
        private String networkInterface = ConfigValidator.AUTO_VALUE;
        private List<String> networkInterfaceExcludes = List.of();
        private String motd = DEFAULT_MOTD;
        private boolean debug = false;
        private String language = DEFAULT_LANGUAGE;
        private boolean metricsEnabled = true;
        private boolean updateCheck = true;

        private Builder() {
        }

        private Builder(BroadcastConfig source) {
            this.broadcastEnabled = source.broadcastEnabled;
            this.broadcastIntervalMs = source.broadcastIntervalMs;
            this.serverPort = source.serverPort;
            this.multicastAddress = source.multicastAddress;
            this.multicastPort = source.multicastPort;
            this.ttl = source.ttl;
            this.networkInterface = source.networkInterface;
            this.networkInterfaceExcludes = source.networkInterfaceExcludes;
            this.motd = source.motd;
            this.debug = source.debug;
            this.language = source.language;
            this.metricsEnabled = source.metricsEnabled;
            this.updateCheck = source.updateCheck;
        }

        public Builder broadcastEnabled(boolean broadcastEnabled) {
            this.broadcastEnabled = broadcastEnabled;
            return this;
        }

        public Builder broadcastIntervalMs(long broadcastIntervalMs) {
            this.broadcastIntervalMs = broadcastIntervalMs;
            return this;
        }

        public Builder serverPort(int serverPort) {
            this.serverPort = serverPort;
            return this;
        }

        public Builder multicastAddress(String multicastAddress) {
            this.multicastAddress = multicastAddress;
            return this;
        }

        public Builder multicastPort(int multicastPort) {
            this.multicastPort = multicastPort;
            return this;
        }

        public Builder ttl(int ttl) {
            this.ttl = ttl;
            return this;
        }

        public Builder networkInterface(String networkInterface) {
            this.networkInterface = networkInterface;
            return this;
        }

        public Builder networkInterfaceExcludes(List<String> networkInterfaceExcludes) {
            this.networkInterfaceExcludes = networkInterfaceExcludes;
            return this;
        }

        public Builder motd(String motd) {
            this.motd = motd;
            return this;
        }

        public Builder debug(boolean debug) {
            this.debug = debug;
            return this;
        }

        public Builder language(String language) {
            this.language = language;
            return this;
        }

        public Builder metricsEnabled(boolean metricsEnabled) {
            this.metricsEnabled = metricsEnabled;
            return this;
        }

        public Builder updateCheck(boolean updateCheck) {
            this.updateCheck = updateCheck;
            return this;
        }

        public BroadcastConfig build() {
            return new BroadcastConfig(
                    broadcastEnabled,
                    broadcastIntervalMs,
                    serverPort,
                    multicastAddress,
                    multicastPort,
                    ttl,
                    networkInterface,
                    networkInterfaceExcludes,
                    motd,
                    debug,
                    language,
                    metricsEnabled,
                    updateCheck
            );
        }
    }
}
