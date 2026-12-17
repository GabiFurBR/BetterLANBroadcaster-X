package com.betterlanbroadcasterx.core.i18n;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlTranslationServiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Registers all 18 required locales with complete key parity and English default")
    void allEighteenLocalesAreRegisteredAndComplete() {
        List<String> expectedCodes = List.of(
                "en-US", "pt-BR", "pt-PT", "es-ES", "es-MX", "fr-FR",
                "de-DE", "it-IT", "nl-NL", "pl-PL", "ru-RU", "uk-UA",
                "tr-TR", "zh-CN", "zh-TW", "ja-JP", "ko-KR", "id-ID"
        );
        assertEquals(18, SupportedLocale.values().length);
        assertEquals(expectedCodes, SupportedLocale.allCodes());
        assertEquals(SupportedLocale.EN_US, SupportedLocale.DEFAULT);
        assertEquals(SupportedLocale.EN_US, SupportedLocale.FALLBACK);

        YamlTranslationService service = new YamlTranslationService();
        assertEquals(SupportedLocale.EN_US, service.activeLocale());
        assertFalse(service.canonicalKeys().isEmpty());

        for (SupportedLocale locale : SupportedLocale.values()) {
            TranslationValidationResult validation = service.validate(locale);
            assertTrue(validation.valid(), "Locale " + locale.code() + " must be valid YAML");
            assertEquals(Set.of(), validation.missingKeys(), "Locale " + locale.code() + " has missing keys");
            assertEquals(Set.of(), validation.extraKeys(), "Locale " + locale.code() + " has unexpected extra keys");
            assertEquals(Set.of(), service.missingKeys(locale));
        }
    }

    @Test
    @DisplayName("Parses canonical BCP-47 tags, underscores, and legacy short aliases")
    void parsesLocaleAliases() {
        assertEquals(SupportedLocale.PT_BR, SupportedLocale.parse("pt-BR").orElseThrow());
        assertEquals(SupportedLocale.PT_BR, SupportedLocale.parse("pt_br").orElseThrow());
        assertEquals(SupportedLocale.PT_BR, SupportedLocale.parse("br").orElseThrow());
        assertEquals(SupportedLocale.EN_US, SupportedLocale.parse("en").orElseThrow());
        assertEquals(SupportedLocale.ZH_CN, SupportedLocale.parse("zh").orElseThrow());
        assertEquals(SupportedLocale.ZH_TW, SupportedLocale.parse("zh-tw").orElseThrow());
        assertTrue(SupportedLocale.parse("xx-YY").isEmpty());
    }

    @Test
    @DisplayName("Interpolates named placeholders in a single pass and handles unknown keys safely")
    void interpolatesPlaceholdersAndHandlesMissingKeysSafely() {
        YamlTranslationService service = new YamlTranslationService();
        service.setActiveLocale(SupportedLocale.EN_US);

        String formatted = service.translate(
                "command.status.multicast",
                Map.of("address", "224.0.2.60", "port", "4445", "ttl", "1")
        );
        assertEquals("Multicast endpoint: 224.0.2.60:4445 (TTL: 1)", formatted);

        // Replacement containing another placeholder token must not be double-expanded.
        String noDoubleExpand = YamlTranslationService.interpolate(
                "A={first}, B={second}",
                Map.of("first", "{second}", "second", "REAL")
        );
        assertEquals("A={second}, B=REAL", noDoubleExpand);

        // Unknown key safely returns key itself without crashing.
        assertEquals("non.existent.translation.key", service.translate("non.existent.translation.key"));
    }

    @Test
    @DisplayName("Generates missing external files, applies external overrides, and falls back to en-US")
    void generatesExternalDefaultsAndAppliesOverridesWithEnglishFallback() throws IOException {
        Path langDir = tempDir.resolve("languages");
        YamlTranslationService service = new YamlTranslationService(langDir, true, BlbxLogger.noop());

        for (SupportedLocale locale : SupportedLocale.values()) {
            assertTrue(Files.exists(langDir.resolve(locale.fileName())), "Missing generated file: " + locale.fileName());
        }

        // Edit pt-BR.yml externally to override one key and keep rest via bundled/fallback.
        Path ptBrFile = langDir.resolve("pt-BR.yml");
        Files.writeString(
                ptBrFile,
                "command:\n  start:\n    success: \"Custom PT-BR Start!\"\n",
                StandardCharsets.UTF_8
        );

        TranslationReloadResult reloadResult = service.reload();
        assertFalse(reloadResult.hasErrors());
        assertEquals(18, reloadResult.externalOverridesLoaded());

        service.setActiveLocale(SupportedLocale.PT_BR);
        assertEquals("Custom PT-BR Start!", service.translate("command.start.success"));
        // Non-overridden key still resolves cleanly.
        assertTrue(service.translate("command.stop.success").contains("parada"));

        // External override containing only a custom key validates as incomplete (missing canonical keys).
        TranslationValidationResult validation = service.validate(SupportedLocale.PT_BR);
        assertTrue(validation.valid());
        assertFalse(validation.isComplete());
        assertTrue(validation.missingKeys().contains("command.stop.success"));
    }

    @Test
    @DisplayName("Handles malformed external translation file safely without overwriting user file on disk")
    void handlesMalformedExternalFileSafelyWithoutOverwriting() throws IOException {
        Path langDir = tempDir.resolve("languages");
        Files.createDirectories(langDir);
        Path brokenPtBr = langDir.resolve("pt-BR.yml");
        String malformedContent = "command:\n  help:\n    title: [broken yaml\n";
        Files.writeString(brokenPtBr, malformedContent, StandardCharsets.UTF_8);

        YamlTranslationService service = new YamlTranslationService(langDir, false, BlbxLogger.noop());
        TranslationReloadResult reload = service.reload();

        assertTrue(reload.hasErrors());
        assertTrue(reload.externalErrors().containsKey(SupportedLocale.PT_BR));
        // User's malformed file must remain byte-for-byte untouched on disk.
        assertEquals(malformedContent, Files.readString(brokenPtBr, StandardCharsets.UTF_8));

        // Validation reports invalid file clearly.
        TranslationValidationResult validation = service.validate(SupportedLocale.PT_BR);
        assertFalse(validation.valid());

        // Translations still work safely using bundled pt-BR defaults.
        service.setActiveLocale(SupportedLocale.PT_BR);
        assertEquals("===== Ajuda do BetterLANBroadcasterX =====", service.translate("command.help.title"));
    }
}
