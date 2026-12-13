package com.betterlanbroadcasterx.core.lifecycle;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lock-free, thread-safe finite state machine enforcing legal {@link BroadcasterState} transitions.
 *
 * <p>Using an {@link AtomicReference} ensures state guards never require holding a monitor across
 * blocking network I/O or scheduler operations.</p>
 */
public final class BroadcasterStateMachine {

    private static final Map<BroadcasterState, Set<BroadcasterState>> ALLOWED_TRANSITIONS = createTransitions();

    private final AtomicReference<BroadcasterState> state = new AtomicReference<>(BroadcasterState.STOPPED);

    public BroadcasterState current() {
        return state.get();
    }

    /**
     * Atomically transitions from {@code expected} to {@code next} if the transition is legal.
     *
     * @return {@code true} if the transition succeeded, {@code false} if current state did not match {@code expected}
     * @throws IllegalStateException if the transition {@code expected -> next} is never permitted
     */
    public boolean compareAndTransition(BroadcasterState expected, BroadcasterState next) {
        Objects.requireNonNull(expected, "expected must not be null");
        Objects.requireNonNull(next, "next must not be null");
        if (!isTransitionAllowed(expected, next)) {
            throw new IllegalStateException("Illegal broadcaster state transition: " + expected + " -> " + next);
        }
        return state.compareAndSet(expected, next);
    }

    /**
     * Atomically transitions the current state to {@code next}, throwing {@link IllegalStateException}
     * if the transition from the current state is not permitted.
     *
     * @return the previous state prior to transition
     */
    public BroadcasterState transitionTo(BroadcasterState next) {
        Objects.requireNonNull(next, "next must not be null");
        while (true) {
            BroadcasterState current = state.get();
            if (!isTransitionAllowed(current, next)) {
                throw new IllegalStateException(
                        "Cannot transition broadcaster from " + current + " to " + next + "."
                );
            }
            if (state.compareAndSet(current, next)) {
                return current;
            }
        }
    }

    /**
     * Transitions the state machine into the terminal {@link BroadcasterState#SHUTDOWN} state.
     * Calling this method when already shut down is an idempotent no-op returning {@code false}.
     */
    public boolean markShutdown() {
        while (true) {
            BroadcasterState current = state.get();
            if (current == BroadcasterState.SHUTDOWN) {
                return false;
            }
            if (state.compareAndSet(current, BroadcasterState.SHUTDOWN)) {
                return true;
            }
        }
    }

    public static boolean isTransitionAllowed(BroadcasterState from, BroadcasterState to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        Set<BroadcasterState> allowed = ALLOWED_TRANSITIONS.get(from);
        return allowed != null && allowed.contains(to);
    }

    private static Map<BroadcasterState, Set<BroadcasterState>> createTransitions() {
        Map<BroadcasterState, Set<BroadcasterState>> transitions = new EnumMap<>(BroadcasterState.class);
        transitions.put(BroadcasterState.STOPPED, EnumSet.of(BroadcasterState.STARTING, BroadcasterState.SHUTDOWN));
        transitions.put(
                BroadcasterState.STARTING,
                EnumSet.of(BroadcasterState.RUNNING, BroadcasterState.FAILED, BroadcasterState.STOPPING, BroadcasterState.SHUTDOWN)
        );
        transitions.put(
                BroadcasterState.RUNNING,
                EnumSet.of(BroadcasterState.STOPPING, BroadcasterState.FAILED, BroadcasterState.SHUTDOWN)
        );
        transitions.put(
                BroadcasterState.STOPPING,
                EnumSet.of(BroadcasterState.STOPPED, BroadcasterState.SHUTDOWN)
        );
        transitions.put(
                BroadcasterState.FAILED,
                EnumSet.of(BroadcasterState.STARTING, BroadcasterState.STOPPED, BroadcasterState.SHUTDOWN)
        );
        transitions.put(BroadcasterState.SHUTDOWN, EnumSet.noneOf(BroadcasterState.class));
        return transitions;
    }
}
