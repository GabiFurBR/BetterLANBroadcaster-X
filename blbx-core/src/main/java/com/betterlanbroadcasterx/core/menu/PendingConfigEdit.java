package com.betterlanbroadcasterx.core.menu;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;

import java.util.Objects;

/**
 * Immutable pending configuration change staged in a {@link ControlPanelSession} before confirmation
 * and persistence through {@link com.betterlanbroadcasterx.core.admin.BlbxAdminService}.
 */
public record PendingConfigEdit(
        String settingKey,
        String currentDisplayValue,
        String proposedDisplayValue,
        BroadcastConfig proposedConfig,
        boolean requiresConfirmation,
        boolean confirmed
) {

    public PendingConfigEdit {
        if (settingKey == null || settingKey.isBlank()) {
            throw new IllegalArgumentException("settingKey must not be null or blank.");
        }
        Objects.requireNonNull(currentDisplayValue, "currentDisplayValue must not be null");
        Objects.requireNonNull(proposedDisplayValue, "proposedDisplayValue must not be null");
        Objects.requireNonNull(proposedConfig, "proposedConfig must not be null");
    }

    public boolean canSave() {
        return !requiresConfirmation || confirmed;
    }

    public PendingConfigEdit confirm() {
        if (confirmed) {
            return this;
        }
        return new PendingConfigEdit(
                settingKey,
                currentDisplayValue,
                proposedDisplayValue,
                proposedConfig,
                requiresConfirmation,
                true
        );
    }
}
