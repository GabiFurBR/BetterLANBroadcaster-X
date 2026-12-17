package com.betterlanbroadcasterx.core.diagnostics;

import com.betterlanbroadcasterx.core.admin.InterfaceDiagnostics;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Finds out why a server does not appear, or cannot be joined, on the Multiplayer screen.
 *
 * <p>Only this computer can be checked. Firewalls on other computers and routers that isolate devices are
 * out of reach, so the report always ends with a reminder about them.</p>
 */
public final class LanDoctor {

    /** Above this interval the server is still found, but players wait too long for it. */
    static final long SLOW_INTERVAL_MS = 5_000L;

    private static final String KEY = "command.doctor.";
    private static final String LOCALHOST = "127.0.0.1";
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(1_500);
    private static final long MIN_LISTEN_MS = 2_000L;
    private static final long MAX_LISTEN_MS = 6_000L;

    private final LanProbe probe;
    private final BlbxLogger logger;

    public LanDoctor(LanProbe probe, BlbxLogger logger) {
        this.probe = Objects.requireNonNull(probe, "probe must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    /**
     * Runs every check. Blocks for a few seconds: see {@link LanProbe} for the threads that must not call it.
     */
    public DoctorReport diagnose(
            BroadcastConfig config,
            BroadcasterStatus status,
            InterfaceDiagnostics interfaces
    ) {
        List<DoctorFinding> findings = new ArrayList<>();
        checkState(config, status, findings);
        checkProtocol(config, findings);
        checkInterfaces(config, status, interfaces, findings);
        if (status.isRunning()) {
            checkAnnouncement(config, status, findings);
            checkPort(config, status, findings);
        }
        findings.add(new DoctorFinding(DoctorSeverity.INFO, KEY + "tip_footer", Map.of(), null));
        return new DoctorReport(findings);
    }

    private static void checkState(BroadcastConfig config, BroadcasterStatus status, List<DoctorFinding> findings) {
        if (status.isRunning()) {
            findings.add(ok("item_broadcast_running", Map.of()));
        } else if (status.state() == BroadcasterState.STARTING) {
            findings.add(new DoctorFinding(
                    DoctorSeverity.INFO, KEY + "item_broadcast_starting", Map.of(), null));
        } else if (status.state() == BroadcasterState.FAILED) {
            // Only a broadcast that should be on is retried in the background.
            findings.add(problem(
                    "item_broadcast_failed",
                    Map.of("error", Objects.requireNonNullElse(status.lastError(), "?")),
                    config.broadcastEnabled() ? "solution_retry" : "solution_start"
            ));
        } else {
            findings.add(problem("item_broadcast_stopped", Map.of(), "solution_start"));
        }
    }

    private static void checkProtocol(BroadcastConfig config, List<DoctorFinding> findings) {
        if (!usesMinecraftEndpoint(config)) {
            findings.add(problem(
                    "item_multicast_mismatch",
                    Map.of("address", config.multicastAddress(), "port", Integer.toString(config.multicastPort())),
                    "solution_multicast"
            ));
        }
        if (config.broadcastIntervalMs() > SLOW_INTERVAL_MS) {
            findings.add(warning(
                    "item_interval_warning",
                    Map.of("interval", Long.toString(config.broadcastIntervalMs())),
                    "solution_interval"
            ));
        }
    }

    private static void checkInterfaces(
            BroadcastConfig config,
            BroadcasterStatus status,
            InterfaceDiagnostics diagnostics,
            List<DoctorFinding> findings
    ) {
        if (diagnostics.hasSelectionError()) {
            if (!ConfigValidator.AUTO_VALUE.equalsIgnoreCase(config.networkInterface())) {
                findings.add(problem(
                        "item_interfaces_error",
                        Map.of("error", diagnostics.selectionError()),
                        "solution_interfaces_auto"
                ));
            } else {
                boolean excluded = diagnostics.excluded().stream()
                        .anyMatch(NetworkInterfaceDescriptor::isMulticastEligible);
                findings.add(problem(
                        "item_interfaces_none",
                        Map.of(),
                        excluded ? "solution_interfaces_check" : "solution_network"
                ));
            }
            return;
        }

        // While running, what matters is what is really in use, not what would be selected now.
        List<NetworkInterfaceDescriptor> used = status.isRunning() ? status.activeInterfaces() : diagnostics.selected();
        findings.add(ok("item_interfaces_ok", Map.of(
                "count", Integer.toString(used.size()),
                "interfaces", describe(used)
        )));
        if (!used.isEmpty() && used.stream().allMatch(LanDoctor::hasOnlySelfAssignedAddress)) {
            findings.add(warning("item_interfaces_only_linklocal", Map.of(), "solution_network"));
        }
    }

    private void checkAnnouncement(BroadcastConfig config, BroadcasterStatus status, List<DoctorFinding> findings) {
        if (!usesMinecraftEndpoint(config)) {
            return;
        }
        DoctorFinding notVerified = new DoctorFinding(
                DoctorSeverity.INFO, KEY + "item_announcement_not_verified", Map.of(), null);
        if (config.broadcastIntervalMs() > SLOW_INTERVAL_MS) {
            findings.add(notVerified);
            return;
        }

        LanProbe.Capture capture;
        try {
            capture = probe.listen(status.activeInterfaces(), status.advertisedPort(), listenTime(config));
        } catch (IOException | RuntimeException exception) {
            logger.debug("Could not listen for LAN announcements: " + exception.getMessage());
            findings.add(notVerified);
            return;
        }

        List<NetworkInterfaceDescriptor> silent = new ArrayList<>();
        boolean duplicated = false;
        for (NetworkInterfaceDescriptor descriptor : status.activeInterfaces()) {
            if (!capture.interfaceNames().contains(descriptor.name())) {
                continue;
            }
            int senders = countSenders(descriptor, capture.senders());
            if (senders == 0) {
                silent.add(descriptor);
            }
            duplicated |= senders > 1;
        }

        if (silent.isEmpty()) {
            findings.add(ok(
                    "item_announcement_heard",
                    Map.of("count", Integer.toString(capture.interfaceNames().size()))
            ));
        } else {
            boolean nobodyHears = silent.size() == capture.interfaceNames().size();
            findings.add(new DoctorFinding(
                    nobodyHears ? DoctorSeverity.PROBLEM : DoctorSeverity.WARNING,
                    KEY + "item_announcement_missing",
                    Map.of("interfaces", describe(silent)),
                    KEY + "solution_announcement"
            ));
        }
        if (duplicated) {
            findings.add(warning("item_duplicate_announcement", Map.of(), "solution_duplicate"));
        }
    }

    private void checkPort(BroadcastConfig config, BroadcasterStatus status, List<DoctorFinding> findings) {
        Set<String> hosts = new LinkedHashSet<>();
        status.activeInterfaces().forEach(descriptor -> descriptor.primaryIpv4().ifPresent(hosts::add));
        if (hosts.isEmpty()) {
            return;
        }
        hosts.add(LOCALHOST);

        Set<String> reachable;
        try {
            reachable = probe.reachableHosts(hosts, status.advertisedPort(), CONNECT_TIMEOUT);
        } catch (IOException | RuntimeException exception) {
            logger.debug("Could not test the server port: " + exception.getMessage());
            return;
        }

        List<NetworkInterfaceDescriptor> closed = status.activeInterfaces().stream()
                .filter(descriptor -> descriptor.primaryIpv4().filter(reachable::contains).isEmpty())
                .toList();
        Map<String, String> args = Map.of("port", Integer.toString(status.advertisedPort()));
        if (closed.isEmpty()) {
            findings.add(ok("item_port_ok", args));
        } else if (closed.size() < status.activeInterfaces().size()) {
            findings.add(warning(
                    "item_port_partial",
                    Map.of("port", Integer.toString(status.advertisedPort()), "interfaces", describe(closed)),
                    "solution_port_bind"
            ));
        } else if (reachable.contains(LOCALHOST)) {
            findings.add(problem("item_port_local_only", args, "solution_port_bind"));
        } else {
            findings.add(problem(
                    "item_port_failed",
                    args,
                    config.isAutoPort() ? "solution_port_bind" : "solution_port_auto"
            ));
        }
    }

    /**
     * Counts distinct senders on this interface. BLBX keeps one UDP port per interface, so a second one
     * means that something else on this computer is announcing the same server.
     */
    private static int countSenders(NetworkInterfaceDescriptor descriptor, Set<InetSocketAddress> senders) {
        Set<InetSocketAddress> own = new HashSet<>();
        for (InetSocketAddress sender : senders) {
            if (descriptor.ipv4Addresses().contains(sender.getAddress().getHostAddress())) {
                own.add(sender);
            }
        }
        return own.size();
    }

    private static Duration listenTime(BroadcastConfig config) {
        long twoAnnouncements = config.broadcastIntervalMs() * 2 + 500L;
        return Duration.ofMillis(Math.min(MAX_LISTEN_MS, Math.max(MIN_LISTEN_MS, twoAnnouncements)));
    }

    private static boolean usesMinecraftEndpoint(BroadcastConfig config) {
        return LanDiscoveryProtocol.DEFAULT_MULTICAST_ADDRESS.equals(config.multicastAddress())
                && LanDiscoveryProtocol.DEFAULT_MULTICAST_PORT == config.multicastPort();
    }

    private static boolean hasOnlySelfAssignedAddress(NetworkInterfaceDescriptor descriptor) {
        return descriptor.primaryIpv4().filter(address -> address.startsWith("169.254.")).isPresent();
    }

    private static String describe(List<NetworkInterfaceDescriptor> interfaces) {
        return interfaces.stream()
                .map(descriptor -> descriptor.displayName() + " (" + descriptor.primaryIpv4().orElse("?") + ')')
                .collect(Collectors.joining(", "));
    }

    private static DoctorFinding ok(String message, Map<String, String> args) {
        return new DoctorFinding(DoctorSeverity.OK, KEY + message, args, null);
    }

    private static DoctorFinding warning(String message, Map<String, String> args, String solution) {
        return new DoctorFinding(DoctorSeverity.WARNING, KEY + message, args, KEY + solution);
    }

    private static DoctorFinding problem(String message, Map<String, String> args, String solution) {
        return new DoctorFinding(DoctorSeverity.PROBLEM, KEY + message, args, KEY + solution);
    }
}
