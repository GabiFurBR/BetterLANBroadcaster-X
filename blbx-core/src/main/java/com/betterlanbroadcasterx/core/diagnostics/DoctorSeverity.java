package com.betterlanbroadcasterx.core.diagnostics;

/**
 * How much a {@link DoctorFinding} affects the discovery of the server.
 */
public enum DoctorSeverity {
    /** The check passed. */
    OK,
    /** Nothing is wrong, or the check could not be made. */
    INFO,
    /** The server can be found, but not by everyone or not quickly. */
    WARNING,
    /** The server cannot be found or joined until this is fixed. */
    PROBLEM
}
