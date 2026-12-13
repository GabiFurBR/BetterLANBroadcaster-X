package com.betterlanbroadcasterx.core.i18n;

import java.util.List;
import java.util.Map;

/**
 * Immutable summary returned by {@link TranslationService#reload()}.
 */
public record TranslationReloadResult(
        int loadedLocales,
        int externalOverridesLoaded,
        Map<SupportedLocale, String> externalErrors,
        List<String> warnings
) {

    public TranslationReloadResult {
        externalErrors = externalErrors == null ? Map.of() : Map.copyOf(externalErrors);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public boolean hasErrors() {
        return !externalErrors.isEmpty();
    }
}
