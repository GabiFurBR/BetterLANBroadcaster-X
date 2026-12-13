package com.betterlanbroadcasterx.paper.gui;

import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuView;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Manages independent per-player GUI sessions with explicit expiration, session tokens,
 * and atomic pending text-input claiming for async chat safety.
 */
public final class PaperGuiSessionManager {

    public static final Duration DEFAULT_SESSION_TIMEOUT = Duration.ofMinutes(10);
    public static final Duration DEFAULT_TEXT_INPUT_TIMEOUT = Duration.ofSeconds(60);

    private final Clock clock;
    private final Duration sessionTimeout;
    private final Duration textInputTimeout;
    private final Map<UUID, ActiveGuiSession> sessions = new ConcurrentHashMap<>();

    public PaperGuiSessionManager() {
        this(Clock.systemUTC(), DEFAULT_SESSION_TIMEOUT, DEFAULT_TEXT_INPUT_TIMEOUT);
    }

    public PaperGuiSessionManager(Clock clock, Duration sessionTimeout, Duration textInputTimeout) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.sessionTimeout = Objects.requireNonNull(sessionTimeout, "sessionTimeout must not be null");
        this.textInputTimeout = Objects.requireNonNull(textInputTimeout, "textInputTimeout must not be null");
        if (sessionTimeout.isNegative() || sessionTimeout.isZero()) {
            throw new IllegalArgumentException("sessionTimeout must be strictly positive.");
        }
        if (textInputTimeout.isNegative() || textInputTimeout.isZero()) {
            throw new IllegalArgumentException("textInputTimeout must be strictly positive.");
        }
    }

    public ActiveGuiSession openNewSession(UUID playerUuid, ControlPanelSession coreSession, MenuView initialView) {
        Objects.requireNonNull(playerUuid, "playerUuid must not be null");
        Objects.requireNonNull(coreSession, "coreSession must not be null");
        Objects.requireNonNull(initialView, "initialView must not be null");

        ActiveGuiSession active = new ActiveGuiSession(
                playerUuid,
                UUID.randomUUID(),
                coreSession,
                initialView,
                clock.instant()
        );
        sessions.put(playerUuid, active);
        return active;
    }

    public Optional<ActiveGuiSession> getValidSession(UUID playerUuid, UUID expectedToken) {
        if (playerUuid == null || expectedToken == null) {
            return Optional.empty();
        }
        ActiveGuiSession session = sessions.get(playerUuid);
        if (session == null) {
            return Optional.empty();
        }
        if (!session.sessionToken().equals(expectedToken)) {
            return Optional.empty();
        }
        if (isExpired(session)) {
            expireAndRemove(playerUuid, session);
            return Optional.empty();
        }
        session.touch(clock.instant());
        return Optional.of(session);
    }

    public Optional<ActiveGuiSession> getAwaitingTextInput(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        ActiveGuiSession session = sessions.get(playerUuid);
        if (session == null || !session.isAwaitingTextInput()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (isExpired(session, now) || session.isTextInputTimedOut(now)) {
            session.clearAwaitingTextInput();
            if (isExpired(session, now)) {
                expireAndRemove(playerUuid, session);
            }
            return Optional.empty();
        }
        session.touch(now);
        return Optional.of(session);
    }

    /**
     * Atomically claims an active, non-expired pending text-input request for {@code playerUuid}.
     *
     * <p>Safe to invoke from asynchronous chat threads: guarantees that at most one chat message
     * can claim a given text-input prompt, preventing duplicate submissions.</p>
     *
     * @return the session token that owned the text-input prompt, or empty if none was active/valid
     */
    public Optional<UUID> claimAwaitingTextInput(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        ActiveGuiSession session = sessions.get(playerUuid);
        if (session == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (isExpired(session, now)) {
            session.clearAwaitingTextInput();
            expireAndRemove(playerUuid, session);
            return Optional.empty();
        }
        if (!session.tryClaimTextInput(now)) {
            return Optional.empty();
        }
        session.touch(now);
        return Optional.of(session.sessionToken());
    }

    public void markAwaitingTextInput(ActiveGuiSession session) {
        Objects.requireNonNull(session, "session must not be null");
        Instant now = clock.instant();
        session.setAwaitingTextInput(now.plus(textInputTimeout));
    }

    public Optional<ActiveGuiSession> getSession(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        ActiveGuiSession session = sessions.get(playerUuid);
        if (session != null && isExpired(session)) {
            expireAndRemove(playerUuid, session);
            return Optional.empty();
        }
        return Optional.ofNullable(session);
    }

    public void remove(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        ActiveGuiSession removed = sessions.remove(playerUuid);
        if (removed != null) {
            removed.clearAwaitingTextInput();
            removed.coreSession().clearPendingEdit();
        }
    }

    public int purgeExpired() {
        int purged = 0;
        Instant now = clock.instant();
        for (Map.Entry<UUID, ActiveGuiSession> entry : sessions.entrySet()) {
            ActiveGuiSession session = entry.getValue();
            if (isExpired(session, now)) {
                if (sessions.remove(entry.getKey(), session)) {
                    session.clearAwaitingTextInput();
                    session.coreSession().clearPendingEdit();
                    purged++;
                }
            } else if (session.isAwaitingTextInput() && session.isTextInputTimedOut(now)) {
                session.clearAwaitingTextInput();
            }
        }
        return purged;
    }

    public void clearAll() {
        for (ActiveGuiSession session : sessions.values()) {
            session.clearAwaitingTextInput();
            session.coreSession().clearPendingEdit();
        }
        sessions.clear();
    }

    public int activeCount() {
        return sessions.size();
    }

    private boolean isExpired(ActiveGuiSession session) {
        return isExpired(session, clock.instant());
    }

    private boolean isExpired(ActiveGuiSession session, Instant now) {
        return Duration.between(session.lastActivity(), now).compareTo(sessionTimeout) >= 0;
    }

    private void expireAndRemove(UUID playerUuid, ActiveGuiSession session) {
        if (sessions.remove(playerUuid, session)) {
            session.clearAwaitingTextInput();
            session.coreSession().clearPendingEdit();
        }
    }

    public static final class ActiveGuiSession {
        private final UUID playerUuid;
        private final UUID sessionToken;
        private final ControlPanelSession coreSession;
        private volatile MenuView currentView;
        private volatile Instant lastActivity;
        private volatile boolean transitioning;
        private final AtomicReference<Instant> textInputDeadline = new AtomicReference<>();

        private ActiveGuiSession(
                UUID playerUuid,
                UUID sessionToken,
                ControlPanelSession coreSession,
                MenuView currentView,
                Instant createdAt
        ) {
            this.playerUuid = playerUuid;
            this.sessionToken = sessionToken;
            this.coreSession = coreSession;
            this.currentView = currentView;
            this.lastActivity = createdAt;
        }

        public UUID playerUuid() {
            return playerUuid;
        }

        public UUID sessionToken() {
            return sessionToken;
        }

        public ControlPanelSession coreSession() {
            return coreSession;
        }

        public MenuView currentView() {
            return currentView;
        }

        public void updateView(MenuView newView) {
            this.currentView = Objects.requireNonNull(newView, "newView must not be null");
        }

        public Instant lastActivity() {
            return lastActivity;
        }

        public void touch(Instant now) {
            this.lastActivity = now;
        }

        public boolean isTransitioning() {
            return transitioning;
        }

        public void setTransitioning(boolean transitioning) {
            this.transitioning = transitioning;
        }

        public boolean isAwaitingTextInput() {
            return textInputDeadline.get() != null;
        }

        public void setAwaitingTextInput(Instant deadline) {
            textInputDeadline.set(deadline);
        }

        public void clearAwaitingTextInput() {
            textInputDeadline.set(null);
        }

        public boolean isTextInputTimedOut(Instant now) {
            Instant deadline = textInputDeadline.get();
            return deadline != null && !now.isBefore(deadline);
        }

        boolean tryClaimTextInput(Instant now) {
            while (true) {
                Instant deadline = textInputDeadline.get();
                if (deadline == null) {
                    return false;
                }
                if (!now.isBefore(deadline)) {
                    textInputDeadline.compareAndSet(deadline, null);
                    return false;
                }
                if (textInputDeadline.compareAndSet(deadline, null)) {
                    return true;
                }
            }
        }
    }
}
