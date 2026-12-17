package com.betterlanbroadcasterx.core.i18n;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.HashMap;

/**
 * Official catalog of the 18 built-in locales supported by BetterLANBroadcasterX.
 *
 * <p>New installations use {@link #AUTO_CODE}, which follows the operating system language. Anything
 * unsupported falls back to {@link #EN_US}.</p>
 */
public enum SupportedLocale {

    EN_US("en-US", "English (United States)", "English (US)", List.of("en", "en_us")),
    PT_BR("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", List.of("br", "pt_br", "pt")),
    PT_PT("pt-PT", "Português (Portugal)", "Portuguese (Portugal)", List.of("pt_pt")),
    ES_ES("es-ES", "Español (España)", "Spanish (Spain)", List.of("es", "es_es")),
    ES_MX("es-MX", "Español (México)", "Spanish (Mexico)", List.of("es_mx")),
    FR_FR("fr-FR", "Français (France)", "French (France)", List.of("fr", "fr_fr")),
    DE_DE("de-DE", "Deutsch (Deutschland)", "German (Germany)", List.of("de", "de_de")),
    IT_IT("it-IT", "Italiano (Italia)", "Italian (Italy)", List.of("it", "it_it")),
    NL_NL("nl-NL", "Nederlands (Nederland)", "Dutch (Netherlands)", List.of("nl", "nl_nl")),
    PL_PL("pl-PL", "Polski (Polska)", "Polish (Poland)", List.of("pl", "pl_pl")),
    RU_RU("ru-RU", "Русский (Россия)", "Russian (Russia)", List.of("ru", "ru_ru")),
    UK_UA("uk-UA", "Українська (Україна)", "Ukrainian (Ukraine)", List.of("uk", "uk_ua")),
    TR_TR("tr-TR", "Türkçe (Türkiye)", "Turkish (Turkey)", List.of("tr", "tr_tr")),
    ZH_CN("zh-CN", "简体中文 (中国)", "Chinese (Simplified)", List.of("zh", "zh_cn")),
    ZH_TW("zh-TW", "繁體中文 (台灣)", "Chinese (Traditional)", List.of("zh_tw")),
    JA_JP("ja-JP", "日本語 (日本)", "Japanese (Japan)", List.of("ja", "ja_jp")),
    KO_KR("ko-KR", "한국어 (대한민국)", "Korean (South Korea)", List.of("ko", "ko_kr")),
    ID_ID("id-ID", "Bahasa Indonesia", "Indonesian", List.of("id", "id_id"));

    /** Configuration value that selects the operating system language. */
    public static final String AUTO_CODE = "auto";

    public static final SupportedLocale DEFAULT = EN_US;
    public static final SupportedLocale FALLBACK = EN_US;

    private static final Map<String, SupportedLocale> LOOKUP = buildLookup();
    private static final List<String> ALL_CODES = buildAllCodes();

    private final String code;
    private final String displayName;
    private final String englishName;
    private final List<String> aliases;

    SupportedLocale(String code, String displayName, String englishName, List<String> aliases) {
        this.code = code;
        this.displayName = displayName;
        this.englishName = englishName;
        this.aliases = List.copyOf(aliases);
    }

    /**
     * Canonical BCP-47 locale identifier (for example {@code "pt-BR"} or {@code "en-US"}).
     */
    public String code() {
        return code;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * Always-English locale label used in the English-only terminal startup banner.
     */
    public String englishName() {
        return englishName;
    }

    public List<String> aliases() {
        return aliases;
    }

    public String resourcePath() {
        return "/languages/" + code + ".yml";
    }

    public String fileName() {
        return code + ".yml";
    }

    /**
     * Resolves a canonical code (case-insensitive, hyphen or underscore) or legacy short alias.
     */
    public static Optional<SupportedLocale> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        return Optional.ofNullable(LOOKUP.get(normalized));
    }

    /**
     * Resolves the configured {@code language} value: {@link #AUTO_CODE} follows the operating system,
     * and unknown codes fall back to {@link #FALLBACK}.
     */
    public static SupportedLocale resolveConfigured(String raw) {
        if (raw != null && AUTO_CODE.equalsIgnoreCase(raw.trim())) {
            return closestTo(Locale.getDefault(Locale.Category.DISPLAY));
        }
        return parse(raw).orElse(FALLBACK);
    }

    /**
     * Returns the best built-in match for an arbitrary locale, considering regional variants.
     */
    public static SupportedLocale closestTo(Locale locale) {
        String language = locale.getLanguage();
        String country = locale.getCountry();
        Optional<SupportedLocale> exact = parse(language + "-" + country);
        if (exact.isPresent()) {
            return exact.get();
        }
        return switch (language) {
            case "es" -> country.isEmpty() ? ES_ES : ES_MX;
            case "pt" -> country.isEmpty() ? PT_BR : PT_PT;
            case "zh" -> "Hant".equals(locale.getScript()) || country.equals("HK") || country.equals("MO")
                    ? ZH_TW
                    : ZH_CN;
            default -> parse(language).orElse(FALLBACK);
        };
    }

    public static List<String> allCodes() {
        return ALL_CODES;
    }

    private static Map<String, SupportedLocale> buildLookup() {
        Map<String, SupportedLocale> map = new HashMap<>();
        for (SupportedLocale locale : values()) {
            map.put(locale.code.toLowerCase(Locale.ROOT), locale);
            for (String alias : locale.aliases) {
                map.put(alias.replace('_', '-').toLowerCase(Locale.ROOT), locale);
            }
        }
        return Map.copyOf(map);
    }

    private static List<String> buildAllCodes() {
        List<String> codes = new ArrayList<>(values().length);
        for (SupportedLocale locale : values()) {
            codes.add(locale.code);
        }
        return List.copyOf(codes);
    }
}
