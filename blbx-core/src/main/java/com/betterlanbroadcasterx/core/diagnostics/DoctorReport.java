package com.betterlanbroadcasterx.core.diagnostics;

import java.util.List;

/**
 * Immutable result of a {@link LanDoctor} run, with the findings in the order they should be shown.
 */
public record DoctorReport(List<DoctorFinding> findings) {

    public DoctorReport {
        findings = findings == null ? List.of() : List.copyOf(findings);
    }

    public int count(DoctorSeverity severity) {
        int count = 0;
        for (DoctorFinding finding : findings) {
            if (finding.severity() == severity) {
                count++;
            }
        }
        return count;
    }
}
