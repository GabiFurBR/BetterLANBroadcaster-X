package com.betterlanbroadcasterx.core.i18n;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SupportedLocaleTest {

    @ParameterizedTest
    @CsvSource({
            "pt-BR, PT_BR", "pt, PT_BR", "pt-PT, PT_PT", "pt-AO, PT_PT",
            "es-ES, ES_ES", "es, ES_ES", "es-AR, ES_MX",
            "en-GB, EN_US", "fr-CA, FR_FR",
            "zh-CN, ZH_CN", "zh-SG, ZH_CN", "zh-TW, ZH_TW", "zh-HK, ZH_TW", "zh-Hant, ZH_TW",
            "sv-SE, EN_US", "und, EN_US"
    })
    @DisplayName("Maps any system locale to the closest built-in language, or English")
    void mapsSystemLocale(String systemLocale, SupportedLocale expected) {
        assertEquals(expected, SupportedLocale.closestTo(Locale.forLanguageTag(systemLocale)));
    }

    @Test
    @DisplayName("Explicit codes win over the system language and unknown codes fall back to English")
    void resolvesConfiguredValue() {
        Locale previous = Locale.getDefault(Locale.Category.DISPLAY);
        try {
            Locale.setDefault(Locale.Category.DISPLAY, Locale.GERMANY);
            assertEquals(SupportedLocale.DE_DE, SupportedLocale.resolveConfigured("auto"));
            assertEquals(SupportedLocale.DE_DE, SupportedLocale.resolveConfigured(" AUTO "));
            assertEquals(SupportedLocale.PT_BR, SupportedLocale.resolveConfigured("pt-BR"));
            assertEquals(SupportedLocale.EN_US, SupportedLocale.resolveConfigured("xx"));
            assertEquals(SupportedLocale.EN_US, SupportedLocale.resolveConfigured(null));
        } finally {
            Locale.setDefault(Locale.Category.DISPLAY, previous);
        }
    }
}
