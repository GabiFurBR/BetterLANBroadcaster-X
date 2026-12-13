package com.betterlanbroadcasterx.core.i18n;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import dev.dejvokep.boostedyaml.YamlDocument;
import dev.dejvokep.boostedyaml.block.implementation.Section;
import dev.dejvokep.boostedyaml.settings.dumper.DumperSettings;
import dev.dejvokep.boostedyaml.settings.general.GeneralSettings;
import dev.dejvokep.boostedyaml.settings.loader.LoaderSettings;
import dev.dejvokep.boostedyaml.settings.updater.UpdaterSettings;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * BoostedYAML-backed {@link TranslationService} supporting 18 bundled locales and optional
 * external override files inside a {@code languages/} directory.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li>Default locale is {@link SupportedLocale#PT_BR}; mandatory fallback is {@link SupportedLocale#EN_US}.</li>
 *   <li>Missing external files can be generated atomically from bundled defaults without overwriting
 *       existing user files.</li>
 *   <li>Malformed external YAML files never crash the service and are never overwritten.</li>
 *   <li>Single-pass named placeholder interpolation prevents double-substitution issues.</li>
 *   <li>Snapshots are swapped atomically via {@link AtomicReference}, so {@link #reload()} never
 *       interrupts active broadcasting.</li>
 * </ul>
 */
public final class YamlTranslationService implements TranslationService {

    private static final GeneralSettings GENERAL_SETTINGS = GeneralSettings.builder()
            .setUseDefaults(false)
            .build();
    private static final LoaderSettings LOADER_SETTINGS = LoaderSettings.builder()
            .setCreateFileIfAbsent(false)
            .setAutoUpdate(false)
            .build();

    private final Path languagesDirectory;
    private final boolean generateMissingFiles;
    private final BlbxLogger logger;
    private final Map<SupportedLocale, Map<String, String>> bundledCatalogs;
    private final Set<String> canonicalKeySet;

    private final AtomicReference<SupportedLocale> activeLocaleRef = new AtomicReference<>(SupportedLocale.DEFAULT);
    private final AtomicReference<CatalogSnapshot> snapshotRef;

    /**
     * Creates a translation service using only the 18 bundled classpath resources (no disk I/O).
     */
    public YamlTranslationService() {
        this(null, false, BlbxLogger.noop());
    }

    /**
     * Creates a translation service backed by bundled defaults and optional external overrides under
     * {@code languagesDirectory} (for example {@code <dataDir>/languages}).
     */
    public YamlTranslationService(Path languagesDirectory, boolean generateMissingFiles, BlbxLogger logger) {
        this.languagesDirectory = languagesDirectory;
        this.generateMissingFiles = generateMissingFiles;
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.bundledCatalogs = loadAllBundledCatalogs();

        Map<String, String> fallbackEntries = this.bundledCatalogs.getOrDefault(SupportedLocale.FALLBACK, Map.of());
        this.canonicalKeySet = Set.copyOf(fallbackEntries.keySet());
        this.snapshotRef = new AtomicReference<>(new CatalogSnapshot(this.bundledCatalogs, Map.of()));
        reload();
    }

    @Override
    public SupportedLocale activeLocale() {
        return activeLocaleRef.get();
    }

    @Override
    public void setActiveLocale(SupportedLocale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        activeLocaleRef.set(locale);
    }

    @Override
    public String translate(String key) {
        return translate(activeLocaleRef.get(), key, Map.of());
    }

    @Override
    public String translate(String key, Map<String, ?> placeholders) {
        return translate(activeLocaleRef.get(), key, placeholders);
    }

    @Override
    public String translate(SupportedLocale locale, String key, Map<String, ?> placeholders) {
        if (key == null || key.isBlank()) {
            return "";
        }
        SupportedLocale effectiveLocale = locale == null ? SupportedLocale.DEFAULT : locale;
        String template = resolveRawTemplate(effectiveLocale, key);
        if (template == null) {
            return key;
        }
        return interpolate(template, placeholders);
    }

    @Override
    public boolean hasKey(SupportedLocale locale, String key) {
        if (locale == null || key == null || key.isBlank()) {
            return false;
        }
        CatalogSnapshot snapshot = snapshotRef.get();
        Map<String, String> effective = snapshot.effectiveCatalogs.get(locale);
        return effective != null && effective.containsKey(key);
    }

    @Override
    public Set<String> missingKeys(SupportedLocale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        CatalogSnapshot snapshot = snapshotRef.get();
        Map<String, String> effective = snapshot.effectiveCatalogs.getOrDefault(locale, Map.of());
        Set<String> missing = new LinkedHashSet<>();
        for (String canonical : canonicalKeySet) {
            if (!effective.containsKey(canonical)) {
                missing.add(canonical);
            }
        }
        return Set.copyOf(missing);
    }

    @Override
    public Set<String> canonicalKeys() {
        return canonicalKeySet;
    }

    @Override
    public TranslationReloadResult reload() {
        Map<SupportedLocale, Map<String, String>> merged = new EnumMap<>(SupportedLocale.class);
        Map<SupportedLocale, String> externalErrors = new EnumMap<>(SupportedLocale.class);
        List<String> warnings = new ArrayList<>();
        int externalLoadedCount = 0;

        if (languagesDirectory != null && generateMissingFiles) {
            generateMissingExternalFiles(warnings);
        }

        for (SupportedLocale locale : SupportedLocale.values()) {
            Map<String, String> base = bundledCatalogs.getOrDefault(locale, Map.of());
            Map<String, String> combined = new LinkedHashMap<>(base);

            if (languagesDirectory != null) {
                Path externalFile = languagesDirectory.resolve(locale.fileName());
                if (Files.exists(externalFile)) {
                    try {
                        Map<String, String> overrides = parseExternalFile(externalFile);
                        combined.putAll(overrides);
                        externalLoadedCount++;
                    } catch (IOException exception) {
                        String message = exception.getMessage() != null
                                ? exception.getMessage()
                                : exception.getClass().getSimpleName();
                        externalErrors.put(locale, message);
                        warnings.add("Invalid external language file '" + locale.fileName() + "': " + message);
                        logger.warn("Failed to load external language override '" + externalFile
                                + "'; keeping built-in defaults without modifying user file.", exception);
                    }
                }
            }

            merged.put(locale, Collections.unmodifiableMap(combined));
        }

        snapshotRef.set(new CatalogSnapshot(Collections.unmodifiableMap(merged), Collections.unmodifiableMap(externalErrors)));
        return new TranslationReloadResult(merged.size(), externalLoadedCount, externalErrors, warnings);
    }

    @Override
    public TranslationValidationResult validate(SupportedLocale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        if (languagesDirectory != null) {
            Path externalFile = languagesDirectory.resolve(locale.fileName());
            if (Files.exists(externalFile)) {
                try {
                    Map<String, String> entries = parseExternalFile(externalFile);
                    return buildValidationResult(locale, entries);
                } catch (IOException exception) {
                    return new TranslationValidationResult(
                            locale,
                            false,
                            canonicalKeySet,
                            Set.of(),
                            exception.getMessage()
                    );
                }
            }
        }
        Map<String, String> bundled = bundledCatalogs.getOrDefault(locale, Map.of());
        return buildValidationResult(locale, bundled);
    }

    public Path languagesDirectory() {
        return languagesDirectory;
    }

    private String resolveRawTemplate(SupportedLocale locale, String key) {
        CatalogSnapshot snapshot = snapshotRef.get();
        Map<String, String> requested = snapshot.effectiveCatalogs.get(locale);
        if (requested != null) {
            String value = requested.get(key);
            if (value != null) {
                return value;
            }
        }

        if (locale != SupportedLocale.FALLBACK) {
            Map<String, String> fallback = snapshot.effectiveCatalogs.get(SupportedLocale.FALLBACK);
            if (fallback != null) {
                String value = fallback.get(key);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    private TranslationValidationResult buildValidationResult(SupportedLocale locale, Map<String, String> entries) {
        Set<String> missing = new LinkedHashSet<>();
        for (String key : canonicalKeySet) {
            if (!entries.containsKey(key)) {
                missing.add(key);
            }
        }
        Set<String> extra = new LinkedHashSet<>();
        for (String key : entries.keySet()) {
            if (!canonicalKeySet.contains(key)) {
                extra.add(key);
            }
        }
        return new TranslationValidationResult(locale, true, missing, extra, null);
    }

    private Map<SupportedLocale, Map<String, String>> loadAllBundledCatalogs() {
        Map<SupportedLocale, Map<String, String>> result = new EnumMap<>(SupportedLocale.class);
        for (SupportedLocale locale : SupportedLocale.values()) {
            String resourcePath = locale.resourcePath();
            try (InputStream input = YamlTranslationService.class.getResourceAsStream(resourcePath)) {
                if (input == null) {
                    throw new IllegalStateException("Missing bundled translation resource: " + resourcePath);
                }
                Map<String, String> flattened = parseYamlStream(input, resourcePath);
                result.put(locale, Collections.unmodifiableMap(flattened));
            } catch (IOException exception) {
                throw new IllegalStateException("Failed to load bundled translation resource: " + resourcePath, exception);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private void generateMissingExternalFiles(List<String> warnings) {
        try {
            Files.createDirectories(languagesDirectory);
        } catch (IOException exception) {
            warnings.add("Could not create languages directory: " + exception.getMessage());
            logger.warn("Could not create languages directory '" + languagesDirectory + "'.", exception);
            return;
        }

        for (SupportedLocale locale : SupportedLocale.values()) {
            Path target = languagesDirectory.resolve(locale.fileName());
            if (Files.exists(target)) {
                continue;
            }
            try (InputStream input = YamlTranslationService.class.getResourceAsStream(locale.resourcePath())) {
                if (input == null) {
                    warnings.add("Bundled resource missing for " + locale.code());
                    continue;
                }
                writeAtomically(target, input.readAllBytes());
            } catch (IOException exception) {
                warnings.add("Could not generate default language file '" + locale.fileName() + "': " + exception.getMessage());
                logger.warn("Could not write default language file '" + target + "'.", exception);
            }
        }
    }

    private static Map<String, String> parseExternalFile(Path file) throws IOException {
        if (Files.isDirectory(file)) {
            throw new IOException("Expected translation file but found directory: " + file);
        }
        try (InputStream input = Files.newInputStream(file)) {
            return parseYamlStream(input, file.toString());
        }
    }

    private static Map<String, String> parseYamlStream(InputStream input, String sourceDescription) throws IOException {
        YamlDocument document;
        try {
            document = YamlDocument.create(
                    input,
                    GENERAL_SETTINGS,
                    LOADER_SETTINGS,
                    DumperSettings.DEFAULT,
                    UpdaterSettings.DEFAULT
            );
        } catch (IOException exception) {
            throw new IOException("Could not read translation YAML from " + sourceDescription + ".", exception);
        } catch (RuntimeException exception) {
            throw new IOException(
                    "Malformed translation YAML in " + sourceDescription + ": " + exception.getMessage(),
                    exception
            );
        }

        Map<String, String> flattened = new LinkedHashMap<>();
        flattenSection(document, "", flattened, sourceDescription);
        return flattened;
    }

    private static void flattenSection(
            Section section,
            String prefix,
            Map<String, String> target,
            String sourceDescription
    ) throws IOException {
        for (Object rawKey : section.getKeys()) {
            String keyPart = String.valueOf(rawKey);
            String fullKey = prefix.isEmpty() ? keyPart : prefix + "." + keyPart;
            Object value = section.get(keyPart);
            if (value == null) {
                continue;
            }
            if (value instanceof Section childSection) {
                flattenSection(childSection, fullKey, target, sourceDescription);
            } else if (value instanceof String stringValue) {
                target.put(fullKey, stringValue);
            } else if (value instanceof Number || value instanceof Boolean) {
                target.put(fullKey, String.valueOf(value));
            } else {
                throw new IOException(
                        "Invalid non-scalar translation value for key '" + fullKey + "' in " + sourceDescription + "."
                );
            }
        }
    }

    private static void writeAtomically(Path target, byte[] content) throws IOException {
        Path absoluteTarget = target.toAbsolutePath();
        Path parent = absoluteTarget.getParent();
        if (parent == null) {
            throw new IOException("Target path has no parent directory: " + absoluteTarget);
        }
        Files.createDirectories(parent);

        Path tempFile = Files.createTempFile(parent, ".blbx-lang-", ".yml.tmp");
        boolean moved = false;
        try {
            try (FileChannel channel = FileChannel.open(
                    tempFile,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING
            )) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(tempFile, absoluteTarget, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, absoluteTarget, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * Performs single-pass {@code {name}} placeholder substitution so replacement values containing
     * braces are never re-interpolated.
     */
    public static String interpolate(String template, Map<String, ?> placeholders) {
        if (template == null || template.isEmpty() || placeholders == null || placeholders.isEmpty()) {
            return template == null ? "" : template;
        }

        StringBuilder result = new StringBuilder(template.length() + 16);
        int length = template.length();
        int index = 0;
        while (index < length) {
            char current = template.charAt(index);
            if (current == '{') {
                int closing = template.indexOf('}', index + 1);
                if (closing > index + 1) {
                    String token = template.substring(index + 1, closing);
                    if (placeholders.containsKey(token)) {
                        Object replacement = placeholders.get(token);
                        result.append(replacement == null ? "" : replacement.toString());
                        index = closing + 1;
                        continue;
                    }
                }
            }
            result.append(current);
            index++;
        }
        return result.toString();
    }

    private record CatalogSnapshot(
            Map<SupportedLocale, Map<String, String>> effectiveCatalogs,
            Map<SupportedLocale, String> externalErrors
    ) {
    }
}
