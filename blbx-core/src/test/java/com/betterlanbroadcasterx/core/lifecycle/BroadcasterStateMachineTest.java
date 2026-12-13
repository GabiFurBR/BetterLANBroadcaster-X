package com.betterlanbroadcasterx.core.lifecycle;

import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BroadcasterStateMachineTest {

    @Test
    @DisplayName("Allows normal start, stop, retry-after-failure, and idempotent shutdown lifecycle")
    void allowsValidStateTransitions() {
        BroadcasterStateMachine machine = new BroadcasterStateMachine();
        assertEquals(BroadcasterState.STOPPED, machine.current());

        assertTrue(machine.compareAndTransition(BroadcasterState.STOPPED, BroadcasterState.STARTING));
        assertEquals(BroadcasterState.STARTING, machine.current());

        assertEquals(BroadcasterState.STARTING, machine.transitionTo(BroadcasterState.RUNNING));
        assertEquals(BroadcasterState.RUNNING, machine.current());

        assertEquals(BroadcasterState.RUNNING, machine.transitionTo(BroadcasterState.STOPPING));
        assertEquals(BroadcasterState.STOPPING, machine.transitionTo(BroadcasterState.STOPPED));

        assertTrue(machine.compareAndTransition(BroadcasterState.STOPPED, BroadcasterState.STARTING));
        assertEquals(BroadcasterState.STARTING, machine.transitionTo(BroadcasterState.FAILED));
        assertTrue(machine.compareAndTransition(BroadcasterState.FAILED, BroadcasterState.STARTING));

        assertTrue(machine.markShutdown());
        assertEquals(BroadcasterState.SHUTDOWN, machine.current());
        assertFalse(machine.markShutdown());
    }

    @Test
    @DisplayName("Rejects illegal state transitions including restarts after terminal shutdown")
    void rejectsIllegalTransitions() {
        BroadcasterStateMachine machine = new BroadcasterStateMachine();

        assertThrows(IllegalStateException.class, () -> machine.transitionTo(BroadcasterState.RUNNING));
        assertThrows(IllegalStateException.class,
                () -> machine.compareAndTransition(BroadcasterState.STOPPED, BroadcasterState.RUNNING));

        machine.markShutdown();
        assertThrows(IllegalStateException.class, () -> machine.transitionTo(BroadcasterState.STARTING));
        assertThrows(IllegalStateException.class, () -> machine.transitionTo(BroadcasterState.STOPPED));
    }

    @Test
    @DisplayName("BroadcasterStatus validates counters and provides immutable initial snapshot")
    void broadcasterStatusValidatesInvariants() {
        BroadcasterStatus initial = BroadcasterStatus.initial();
        assertEquals(BroadcasterState.STOPPED, initial.state());
        assertFalse(initial.isRunning());
        assertEquals(0, initial.advertisedPort());

        assertThrows(IllegalArgumentException.class,
                () -> new BroadcasterStatus(BroadcasterState.RUNNING, 70_000, List.of(), 0, 0, 0, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new BroadcasterStatus(BroadcasterState.RUNNING, 25565, List.of(), -1, 0, 0, 0, null));
    }
}
