package com.betterlanbroadcasterx.core.i18n;

import java.util.Objects;
import java.util.Set;

/**
 * Immutable validation summary for a bundled or external translation catalog.
 */
public record TranslationValidationResult(
        SupportedLocale locale,
        boolean valid,
        Set<String> missingKeys,
        Set<String> extraKeys,
        String errorMessage
) {

    public TranslationValidationResult {
        Objects.requireNonNull(locale, "locale must not be null");
        missingKeys = missingKeys == null ? Set.of() : Set.copyOf(missingKeys);
        extraKeys = extraKeys == null ? Set.of() : Set.copyOf(extraKeys);
    }

    public boolean isComplete() {
        return valid && missingKeys.isEmpty();
    }
}
