package com.betterlanbroadcasterx.core.diagnostics;

import com.betterlanbroadcasterx.core.admin.InterfaceDiagnostics;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanDoctorTest {

    private static final NetworkInterfaceDescriptor LAN = nic("eth0", "192.168.1.50");
    private static final NetworkInterfaceDescriptor VPN = nic("vpn0", "26.1.2.3");
    private static final YamlTranslationService TRANSLATIONS = new YamlTranslationService();

    private final FakeProbe probe = new FakeProbe();

    @Test
    @DisplayName("A healthy server passes every check")
    void healthyServer() {
        assertEquals(
                List.of(
                        "OK item_broadcast_running",
                        "OK item_interfaces_ok",
                        "OK item_announcement_heard",
                        "OK item_port_ok",
                        "INFO tip_footer"
                ),
                describe(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)))
        );
        assertEquals(Duration.ofMillis(3_500), probe.listenedFor);
        assertEquals(Set.of("192.168.1.50", "26.1.2.3", "127.0.0.1"), probe.connectedTo);
    }

    @Test
    @DisplayName("A stopped or failed broadcast is explained without waiting for the network")
    void broadcastNotRunning() {
        BroadcastConfig disabled = BroadcastConfig.builder().broadcastEnabled(false).build();
        assertEquals(
                List.of(
                        "PROBLEM item_broadcast_stopped > solution_start",
                        "OK item_interfaces_ok",
                        "INFO tip_footer"
                ),
                describe(diagnose(disabled, notRunning(BroadcasterState.STOPPED, null)))
        );

        BroadcasterStatus failed = notRunning(BroadcasterState.FAILED, "no network");
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), failed))
                .contains("PROBLEM item_broadcast_failed > solution_retry"));
        assertTrue(describe(diagnose(disabled, failed))
                .contains("PROBLEM item_broadcast_failed > solution_start"));
        assertNull(probe.listenedFor);
    }

    @Test
    @DisplayName("Settings that hide the server from Minecraft are reported")
    void protocolSettings() {
        BroadcastConfig otherPort = BroadcastConfig.builder().multicastPort(4446).build();
        assertTrue(describe(diagnose(otherPort, running(LAN)))
                .contains("PROBLEM item_multicast_mismatch > solution_multicast"));

        BroadcastConfig slow = BroadcastConfig.builder().broadcastIntervalMs(60_000L).build();
        List<String> findings = describe(diagnose(slow, running(LAN)));
        assertTrue(findings.contains("WARNING item_interval_warning > solution_interval"));
        assertTrue(findings.contains("INFO item_announcement_not_verified"));
        assertNull(probe.listenedFor);
    }

    @Test
    @DisplayName("Interface problems say whether the choice, an exclusion, or the network is at fault")
    void interfaceProblems() {
        BroadcasterStatus failed = notRunning(BroadcasterState.FAILED, "x");
        InterfaceDiagnostics nothing = new InterfaceDiagnostics(List.of(), List.of(), List.of(), "none");
        InterfaceDiagnostics excluded = new InterfaceDiagnostics(List.of(LAN), List.of(), List.of(LAN), "none");
        BroadcastConfig manual = BroadcastConfig.builder().networkInterface("old0").build();

        assertTrue(describe(doctor().diagnose(manual, failed, nothing))
                .contains("PROBLEM item_interfaces_error > solution_interfaces_auto"));
        assertTrue(describe(doctor().diagnose(BroadcastConfig.defaults(), failed, excluded))
                .contains("PROBLEM item_interfaces_none > solution_interfaces_check"));
        assertTrue(describe(doctor().diagnose(BroadcastConfig.defaults(), failed, nothing))
                .contains("PROBLEM item_interfaces_none > solution_network"));

        NetworkInterfaceDescriptor withoutRouter = nic("eth0", "169.254.10.20");
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), running(withoutRouter)))
                .contains("WARNING item_interfaces_only_linklocal > solution_network"));
    }

    @Test
    @DisplayName("Silent interfaces are named, and it is only a problem when no interface works")
    void silentInterfaces() {
        probe.silent = Set.of("26.1.2.3");
        DoctorFinding partial = find(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)), "item_announcement_missing");
        assertEquals(DoctorSeverity.WARNING, partial.severity());
        assertEquals("vpn0 (26.1.2.3)", partial.messageArgs().get("interfaces"));

        probe.silent = Set.of("26.1.2.3", "192.168.1.50");
        DoctorFinding total = find(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)), "item_announcement_missing");
        assertEquals(DoctorSeverity.PROBLEM, total.severity());
    }

    @Test
    @DisplayName("Not being able to listen is never reported as a problem")
    void listeningUnavailable() {
        probe.listenFailure = new IOException("port in use");
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), running(LAN)))
                .contains("INFO item_announcement_not_verified"));

        probe.listenFailure = null;
        probe.notListened = Set.of("vpn0");
        probe.silent = Set.of("26.1.2.3");
        assertEquals("1", find(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)), "item_announcement_heard")
                .messageArgs().get("count"));
    }

    @Test
    @DisplayName("A second announcer on this computer is reported, but other servers on the LAN are not")
    void duplicatedAnnouncements() {
        String duplicated = "WARNING item_duplicate_announcement > solution_duplicate";

        probe.extraSenders = Set.of(new InetSocketAddress("192.168.1.99", 50_000));
        assertFalse(describe(diagnose(BroadcastConfig.defaults(), running(LAN))).contains(duplicated));

        probe.extraSenders = Set.of(new InetSocketAddress("192.168.1.50", 50_001));
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), running(LAN))).contains(duplicated));
    }

    @Test
    @DisplayName("Port problems tell apart a local-only server, a partly open one, and a wrong port")
    void portProblems() {
        probe.closed = Set.of("192.168.1.50", "26.1.2.3");
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)))
                .contains("PROBLEM item_port_local_only > solution_port_bind"));

        probe.closed = Set.of("26.1.2.3", "127.0.0.1");
        DoctorFinding partial = find(diagnose(BroadcastConfig.defaults(), running(LAN, VPN)), "item_port_partial");
        assertEquals(DoctorSeverity.WARNING, partial.severity());
        assertEquals("vpn0 (26.1.2.3)", partial.messageArgs().get("interfaces"));

        probe.closed = Set.of("192.168.1.50", "127.0.0.1");
        assertTrue(describe(diagnose(BroadcastConfig.defaults(), running(LAN)))
                .contains("PROBLEM item_port_failed > solution_port_bind"));
        assertTrue(describe(diagnose(BroadcastConfig.builder().serverPort(25_565).build(), running(LAN)))
                .contains("PROBLEM item_port_failed > solution_port_auto"));
    }

    private DoctorReport diagnose(BroadcastConfig config, BroadcasterStatus status) {
        List<NetworkInterfaceDescriptor> all = List.of(LAN, VPN);
        return doctor().diagnose(config, status, new InterfaceDiagnostics(all, all, List.of(), null));
    }

    private LanDoctor doctor() {
        return new LanDoctor(probe, BlbxLogger.noop());
    }

    /**
     * Summarizes the report and checks that every language can show it, which comparing keys alone would miss.
     */
    private static List<String> describe(DoctorReport report) {
        return report.findings().stream().map(finding -> {
            assertTranslated(finding.messageKey(), finding);
            if (!finding.hasSolution()) {
                return finding.severity() + " " + shortKey(finding.messageKey());
            }
            assertTranslated(finding.solutionKey(), finding);
            return finding.severity() + " " + shortKey(finding.messageKey()) + " > " + shortKey(finding.solutionKey());
        }).toList();
    }

    private static void assertTranslated(String key, DoctorFinding finding) {
        for (SupportedLocale locale : SupportedLocale.values()) {
            assertTrue(TRANSLATIONS.hasKey(locale, key), () -> key + " is missing in " + locale.code());
            String text = TRANSLATIONS.translate(locale, key, finding.messageArgs());
            assertFalse(text.contains("{"), () -> "Unresolved placeholder in " + locale.code() + ": " + text);
        }
    }

    private static DoctorFinding find(DoctorReport report, String key) {
        List<String> summary = describe(report);
        return report.findings().stream()
                .filter(finding -> shortKey(finding.messageKey()).equals(key))
                .findFirst()
                .orElseThrow(() -> new AssertionError(key + " not found in " + summary));
    }

    private static String shortKey(String key) {
        return key.substring(key.lastIndexOf('.') + 1);
    }

    private static BroadcasterStatus running(NetworkInterfaceDescriptor... active) {
        return new BroadcasterStatus(BroadcasterState.RUNNING, 25_565, List.of(active), 1, 1, 0, 1, null);
    }

    private static BroadcasterStatus notRunning(BroadcasterState state, String error) {
        return new BroadcasterStatus(state, 0, List.of(), 0, 0, 0, 0, error);
    }

    private static NetworkInterfaceDescriptor nic(String name, String ip) {
        return new NetworkInterfaceDescriptor(name, name, List.of(ip), true, false, true, false, false);
    }

    /** Behaves like a healthy network unless told otherwise. */
    private static final class FakeProbe implements LanProbe {

        private Set<String> silent = Set.of();
        private Set<String> closed = Set.of();
        private Set<String> notListened = Set.of();
        private Set<InetSocketAddress> extraSenders = Set.of();
        private IOException listenFailure;
        private Duration listenedFor;
        private Set<String> connectedTo;

        @Override
        public Capture listen(List<NetworkInterfaceDescriptor> interfaces, int advertisedPort, Duration duration)
                throws IOException {
            listenedFor = duration;
            if (listenFailure != null) {
                throw listenFailure;
            }
            Set<String> names = new HashSet<>();
            Set<InetSocketAddress> senders = new HashSet<>(extraSenders);
            for (NetworkInterfaceDescriptor nic : interfaces) {
                String ip = nic.primaryIpv4().orElseThrow();
                if (!notListened.contains(nic.name())) {
                    names.add(nic.name());
                }
                if (!silent.contains(ip)) {
                    senders.add(new InetSocketAddress(ip, 40_000));
                }
            }
            return new Capture(names, senders);
        }

        @Override
        public Set<String> reachableHosts(Collection<String> hosts, int port, Duration timeout) {
            connectedTo = Set.copyOf(hosts);
            Set<String> open = new HashSet<>(hosts);
            open.removeAll(closed);
            return open;
        }
    }
}
