package com.betterlanbroadcasterx.core.admin;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.TranslationReloadResult;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;

import java.util.Objects;

/**
 * Immutable administrative diagnostic view aggregating configuration, runtime status,
 * interface discovery, active locale, and core version.
 */
public record AdminDiagnostics(
        BroadcastConfig config,
        BroadcasterStatus status,
        InterfaceDiagnostics interfaces,
        SupportedLocale activeLocale,
        String version,
        TranslationReloadResult lastTranslationReload
) {

    public AdminDiagnostics {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(activeLocale, "activeLocale must not be null");
        Objects.requireNonNull(version, "version must not be null");
    }
}
