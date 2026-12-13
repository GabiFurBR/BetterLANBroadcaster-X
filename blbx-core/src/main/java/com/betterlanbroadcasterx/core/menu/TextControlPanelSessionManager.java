package com.betterlanbroadcasterx.core.menu;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Platform-independent per-player session manager for textual and interactive chat Control Panels
 * (shared by Velocity, BungeeCord/Waterfall, and Sponge adapters).
 *
 * <p>Provides independent sessions keyed by player {@link UUID}, explicit TTL expiration,
 * 1-based numbered {@link MenuEntry} indexing for plain-text fallback navigation, and atomic
 * text-input timeout handling without importing any Minecraft or proxy API.</p>
 */
public final class TextControlPanelSessionManager {

    public static final Duration DEFAULT_SESSION_TIMEOUT = Duration.ofMinutes(10);
    public static final Duration DEFAULT_TEXT_INPUT_TIMEOUT = Duration.ofSeconds(60);

    private final Clock clock;
    private final Duration sessionTimeout;
    private final Duration textInputTimeout;
    private final Map<UUID, ActivePanelSession> sessions = new ConcurrentHashMap<>();

    public TextControlPanelSessionManager() {
        this(Clock.systemUTC(), DEFAULT_SESSION_TIMEOUT, DEFAULT_TEXT_INPUT_TIMEOUT);
    }

    public TextControlPanelSessionManager(Clock clock, Duration sessionTimeout, Duration textInputTimeout) {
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

    public ActivePanelSession openNewSession(
            UUID playerUuid,
            ControlPanelSession coreSession,
            MenuView initialView,
            String commandLabel
    ) {
        Objects.requireNonNull(playerUuid, "playerUuid must not be null");
        Objects.requireNonNull(coreSession, "coreSession must not be null");
        Objects.requireNonNull(initialView, "initialView must not be null");
        String label = (commandLabel == null || commandLabel.isBlank()) ? "blb" : commandLabel;

        ActivePanelSession active = new ActivePanelSession(
                playerUuid,
                UUID.randomUUID(),
                coreSession,
                initialView,
                label,
                clock.instant()
        );
        sessions.put(playerUuid, active);
        return active;
    }

    public Optional<ActivePanelSession> getActiveSession(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        ActivePanelSession session = sessions.get(playerUuid);
        if (session == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (isExpired(session, now)) {
            expireAndRemove(playerUuid, session);
            return Optional.empty();
        }
        if (session.isAwaitingTextInput() && session.isTextInputTimedOut(now)) {
            session.clearAwaitingTextInput();
        }
        session.touch(now);
        return Optional.of(session);
    }

    public void markAwaitingTextInput(ActivePanelSession session) {
        Objects.requireNonNull(session, "session must not be null");
        session.setAwaitingTextInput(clock.instant().plus(textInputTimeout));
    }

    public void remove(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        ActivePanelSession removed = sessions.remove(playerUuid);
        if (removed != null) {
            removed.clearAwaitingTextInput();
            removed.coreSession().clearPendingEdit();
        }
    }

    public int purgeExpired() {
        int purged = 0;
        Instant now = clock.instant();
        for (Map.Entry<UUID, ActivePanelSession> entry : sessions.entrySet()) {
            ActivePanelSession session = entry.getValue();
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
        for (ActivePanelSession session : sessions.values()) {
            session.clearAwaitingTextInput();
            session.coreSession().clearPendingEdit();
        }
        sessions.clear();
    }

    public int activeCount() {
        return sessions.size();
    }

    private boolean isExpired(ActivePanelSession session, Instant now) {
        return Duration.between(session.lastActivity(), now).compareTo(sessionTimeout) >= 0;
    }

    private void expireAndRemove(UUID playerUuid, ActivePanelSession session) {
        if (sessions.remove(playerUuid, session)) {
            session.clearAwaitingTextInput();
            session.coreSession().clearPendingEdit();
        }
    }

    public static final class ActivePanelSession {
        private final UUID playerUuid;
        private final UUID sessionToken;
        private final ControlPanelSession coreSession;
        private volatile MenuView currentView;
        private volatile Map<Integer, MenuEntry> indexedEntries;
        private volatile String commandLabel;
        private volatile Instant lastActivity;
        private final AtomicReference<Instant> textInputDeadline = new AtomicReference<>();

        private ActivePanelSession(
                UUID playerUuid,
                UUID sessionToken,
                ControlPanelSession coreSession,
                MenuView initialView,
                String commandLabel,
                Instant createdAt
        ) {
            this.playerUuid = playerUuid;
            this.sessionToken = sessionToken;
            this.coreSession = coreSession;
            this.commandLabel = commandLabel;
            this.lastActivity = createdAt;
            updateView(initialView);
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

        public Map<Integer, MenuEntry> indexedEntries() {
            return indexedEntries;
        }

        public String commandLabel() {
            return commandLabel;
        }

        public void updateCommandLabel(String label) {
            if (label != null && !label.isBlank()) {
                this.commandLabel = label;
            }
        }

        public void updateView(MenuView newView) {
            Objects.requireNonNull(newView, "newView must not be null");
            this.currentView = newView;
            Map<Integer, MenuEntry> map = new LinkedHashMap<>();
            int index = 1;
            for (MenuEntry entry : newView.entries()) {
                map.put(index++, entry);
            }
            this.indexedEntries = Collections.unmodifiableMap(map);
        }

        public Instant lastActivity() {
            return lastActivity;
        }

        public void touch(Instant now) {
            this.lastActivity = now;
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
    }
}
