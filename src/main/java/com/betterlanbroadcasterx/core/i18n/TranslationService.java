package com.betterlanbroadcasterx.core.i18n;

import java.util.Map;
import java.util.Set;

/**
 * Platform-independent internationalization contract supporting all 18 built-in locales,
 * Brazilian Portuguese defaults, mandatory English fallback, named placeholder interpolation,
 * and safe external YAML overrides.
 */
public interface TranslationService {

    /**
     * Returns the currently active locale (defaults to {@link SupportedLocale#PT_BR}).
     */
    SupportedLocale activeLocale();

    /**
     * Switches the active locale without interrupting active broadcasting.
     */
    void setActiveLocale(SupportedLocale locale);

    /**
     * Looks up a translation key in the active locale with automatic fallback to {@code en-US}.
     * Unknown keys return a safe fallback string rather than throwing.
     */
    String translate(String key);

    /**
     * Looks up a translation key in the active locale and interpolates named {@code {placeholder}} tokens
     * in a single pass.
     */
    String translate(String key, Map<String, ?> placeholders);

    /**
     * Looks up a translation key for a specific locale with fallback to {@code en-US}.
     */
    String translate(SupportedLocale locale, String key, Map<String, ?> placeholders);

    /**
     * Returns {@code true} if the specified locale defines the given key (bundled or external override).
     */
    boolean hasKey(SupportedLocale locale, String key);

    /**
     * Returns canonical keys defined in {@code en-US} that are missing from the specified locale.
     */
    Set<String> missingKeys(SupportedLocale locale);

    /**
     * Returns all canonical keys known to the fallback ({@code en-US}) catalog.
     */
    Set<String> canonicalKeys();

    /**
     * Reloads external translation overrides safely without interrupting active broadcasting or
     * overwriting malformed user files.
     */
    TranslationReloadResult reload();

    /**
     * Validates the external override file (if present) or bundled catalog for the given locale.
     */
    TranslationValidationResult validate(SupportedLocale locale);
}
