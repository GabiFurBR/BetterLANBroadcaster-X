package com.betterlanbroadcasterx.core.platform;

/**
 * Platform-independent permission check contract implemented by command senders and menu viewers.
 */
@FunctionalInterface
public interface PermissionSubject {

    boolean hasPermission(String permission);
}
