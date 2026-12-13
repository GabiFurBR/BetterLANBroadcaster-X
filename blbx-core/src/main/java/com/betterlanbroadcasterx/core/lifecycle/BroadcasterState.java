package com.betterlanbroadcasterx.core.lifecycle;

/**
 * Explicit runtime states for a BetterLANBroadcasterX broadcaster instance.
 */
public enum BroadcasterState {
    /** Initial or intentionally stopped state; eligible to start. */
    STOPPED,
    /** Transitional state while resolving interfaces and opening transport channels. */
    STARTING,
    /** Actively sending periodic LAN discovery announcements. */
    RUNNING,
    /** Transitional state while cancelling scheduled tasks and closing channels. */
    STOPPING,
    /** Startup or recovery failed; eligible to retry start or shut down. */
    FAILED,
    /** Terminal state after permanent shutdown; cannot be restarted. */
    SHUTDOWN
}
