package com.betterlanbroadcasterx.core.menu;

import java.util.Objects;

/**
 * Immutable interaction descriptor bound to a {@link MenuEntry}.
 */
public record MenuAction(
        MenuActionType type,
        MenuSection targetSection,
        String settingKey,
        String proposedValue,
        boolean requiresConfirmation,
        int targetPage
) {

    public MenuAction {
        Objects.requireNonNull(type, "type must not be null");
        if (targetPage < 0) {
            throw new IllegalArgumentException("targetPage must not be negative, got: " + targetPage);
        }
    }

    public static MenuAction none() {
        return new MenuAction(MenuActionType.NONE, null, null, null, false, 0);
    }

    public static MenuAction navigate(MenuSection target) {
        Objects.requireNonNull(target, "target must not be null");
        return new MenuAction(MenuActionType.NAVIGATE, target, null, null, false, 0);
    }

    public static MenuAction toggleBroadcast() {
        return new MenuAction(MenuActionType.TOGGLE_BROADCAST, null, null, null, false, 0);
    }

    public static MenuAction stageEdit(String settingKey, String proposedValue, boolean requiresConfirmation) {
        Objects.requireNonNull(settingKey, "settingKey must not be null");
        return new MenuAction(MenuActionType.STAGE_EDIT, null, settingKey, proposedValue, requiresConfirmation, 0);
    }

    public static MenuAction confirmPending() {
        return new MenuAction(MenuActionType.CONFIRM_PENDING_EDIT, null, null, null, false, 0);
    }

    public static MenuAction cancelPending() {
        return new MenuAction(MenuActionType.CANCEL_PENDING_EDIT, null, null, null, false, 0);
    }

    public static MenuAction savePending() {
        return new MenuAction(MenuActionType.SAVE_PENDING_EDIT, null, null, null, false, 0);
    }

    public static MenuAction reloadAll() {
        return new MenuAction(MenuActionType.RELOAD_ALL, null, null, null, false, 0);
    }

    public static MenuAction requestTextInput(String settingKey) {
        Objects.requireNonNull(settingKey, "settingKey must not be null");
        return new MenuAction(MenuActionType.REQUEST_TEXT_INPUT, null, settingKey, null, false, 0);
    }

    public static MenuAction changePage(int page) {
        return new MenuAction(MenuActionType.CHANGE_PAGE, null, null, null, false, page);
    }

    public static MenuAction close() {
        return new MenuAction(MenuActionType.CLOSE, null, null, null, false, 0);
    }
}
