package com.betterlanbroadcasterx.core.menu;

import java.util.Objects;
import java.util.Optional;

/**
 * Per-viewer session state for navigating the BLBX Control Panel and tracking staged configuration
 * edits without global mutable state.
 */
public final class ControlPanelSession {

    private final String viewerId;
    private MenuSection currentSection = MenuSection.MAIN_DASHBOARD;
    private int currentPage;
    private PendingConfigEdit pendingEdit;
    private String pendingTextInputKey;

    public ControlPanelSession(String viewerId) {
        if (viewerId == null || viewerId.isBlank()) {
            throw new IllegalArgumentException("viewerId must not be null or blank.");
        }
        this.viewerId = viewerId.trim();
    }

    public String viewerId() {
        return viewerId;
    }

    public synchronized MenuSection currentSection() {
        return currentSection;
    }

    public synchronized int currentPage() {
        return currentPage;
    }

    public synchronized Optional<PendingConfigEdit> pendingEdit() {
        return Optional.ofNullable(pendingEdit);
    }

    public synchronized Optional<String> pendingTextInputKey() {
        return Optional.ofNullable(pendingTextInputKey);
    }

    public synchronized void navigateTo(MenuSection section) {
        Objects.requireNonNull(section, "section must not be null");
        this.currentSection = section;
        this.currentPage = 0;
        this.pendingTextInputKey = null;
    }

    public synchronized void setPage(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative.");
        }
        this.currentPage = page;
    }

    public synchronized void stagePendingEdit(PendingConfigEdit edit) {
        this.pendingEdit = Objects.requireNonNull(edit, "edit must not be null");
        this.pendingTextInputKey = null;
    }

    public synchronized void confirmPendingEdit() {
        if (this.pendingEdit != null) {
            this.pendingEdit = this.pendingEdit.confirm();
        }
    }

    public synchronized void clearPendingEdit() {
        this.pendingEdit = null;
        this.pendingTextInputKey = null;
    }

    public synchronized void expectTextInput(String settingKey) {
        this.pendingTextInputKey = Objects.requireNonNull(settingKey, "settingKey must not be null");
    }
}
