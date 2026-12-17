package com.betterlanbroadcasterx.core.diagnostics;

import java.util.Map;
import java.util.Objects;

/**
 * Outcome of one check made by {@link LanDoctor}.
 *
 * @param severity    how much this affects the discovery of the server
 * @param messageKey  translation key describing what was found
 * @param messageArgs named placeholder arguments for {@code messageKey}
 * @param solutionKey translation key telling how to fix it, or {@code null} when there is nothing to do
 */
public record DoctorFinding(
        DoctorSeverity severity,
        String messageKey,
        Map<String, String> messageArgs,
        String solutionKey
) {

    public DoctorFinding {
        Objects.requireNonNull(severity, "severity must not be null");
        Objects.requireNonNull(messageKey, "messageKey must not be null");
        messageArgs = messageArgs == null ? Map.of() : Map.copyOf(messageArgs);
    }

    public boolean hasSolution() {
        return solutionKey != null;
    }
}
