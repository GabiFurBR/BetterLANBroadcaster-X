package com.betterlanbroadcasterx.core.menu;

/**
 * Action types emitted by {@link MenuEntry} items in the BLBX Control Panel.
 */
public enum MenuActionType {
    NAVIGATE,
    TOGGLE_BROADCAST,
    STAGE_EDIT,
    CONFIRM_PENDING_EDIT,
    CANCEL_PENDING_EDIT,
    SAVE_PENDING_EDIT,
    RELOAD_ALL,
    REQUEST_TEXT_INPUT,
    CHANGE_PAGE,
    CLOSE,
    NONE
}
