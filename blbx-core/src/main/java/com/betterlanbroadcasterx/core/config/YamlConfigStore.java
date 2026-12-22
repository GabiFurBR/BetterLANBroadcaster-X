package com.betterlanbroadcasterx.core.config;

import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import dev.dejvokep.boostedyaml.YamlDocument;
import dev.dejvokep.boostedyaml.settings.dumper.DumperSettings;
import dev.dejvokep.boostedyaml.settings.general.GeneralSettings;
import dev.dejvokep.boostedyaml.settings.loader.LoaderSettings;
import dev.dejvokep.boostedyaml.settings.updater.UpdaterSettings;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.locks.ReentrantLock;

/**
 * BoostedYAML-backed {@link ConfigStore} providing comment-preserving, validated, atomic YAML
 * persistence without ever silently overwriting malformed or invalid user configuration files.
 */
public final class YamlConfigStore implements ConfigStore {

    public static final String DEFAULT_CONFIG_RESOURCE = "/config.yml";

    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_DEBUG = "debug";
    public static final String KEY_METRICS_ENABLED = "metrics-enabled";
    public static final String KEY_UPDATE_CHECK = "update-check";
    public static final String KEY_BROADCAST_ENABLED = "broadcast-enabled";
    public static final String KEY_BROADCAST_DELAY_MS = "broadcast-delay-ms";
    public static final String KEY_BROADCAST_PORT = "broadcast-port";
    public static final String KEY_NETWORK_INTERFACE = "network-interface";
    public static final String KEY_NETWORK_INTERFACE_EXCLUDE = "network-interface-exclude";
    public static final String KEY_MOTD = "motd";
    public static final String KEY_MULTICAST_ADDRESS = "multicast-address";
    public static final String KEY_MULTICAST_PORT = "multicast-port";
    public static final String KEY_TTL = "ttl";

    private static final GeneralSettings GENERAL_SETTINGS = GeneralSettings.builder()
            .setUseDefaults(false)
            .build();
    private static final LoaderSettings LOADER_SETTINGS = LoaderSettings.builder()
            .setCreateFileIfAbsent(false)
            .setAutoUpdate(false)
            .build();

    private final Path configFile;
    private final Executor asyncExecutor;
    private final String defaultConfigResource;
    private final BroadcastConfig defaults;
    private final ReentrantLock ioLock = new ReentrantLock();

    public YamlConfigStore(Path configFile) {
        this(configFile, ForkJoinPool.commonPool(), DEFAULT_CONFIG_RESOURCE);
    }

    public YamlConfigStore(Path configFile, BlbxScheduler scheduler) {
        this(configFile, Objects.requireNonNull(scheduler, "scheduler must not be null")::runAsync, DEFAULT_CONFIG_RESOURCE);
    }

    public YamlConfigStore(Path configFile, Executor asyncExecutor) {
        this(configFile, asyncExecutor, DEFAULT_CONFIG_RESOURCE);
    }

    public YamlConfigStore(Path configFile, Executor asyncExecutor, String defaultConfigResource) {
        this(configFile, asyncExecutor, defaultConfigResource, BroadcastConfig.defaults());
    }

    /**
     * For files that offer fewer options than {@code config.yml}. Options the bundled template does not have are
     * never added to the file.
     *
     * @param defaults values of the options missing from the file
     */
    public YamlConfigStore(
            Path configFile,
            Executor asyncExecutor,
            String defaultConfigResource,
            BroadcastConfig defaults
    ) {
        this.configFile = Objects.requireNonNull(configFile, "configFile must not be null");
        this.asyncExecutor = Objects.requireNonNull(asyncExecutor, "asyncExecutor must not be null");
        if (defaultConfigResource == null || defaultConfigResource.isBlank()) {
            throw new IllegalArgumentException("defaultConfigResource must not be null or blank.");
        }
        this.defaultConfigResource = defaultConfigResource;
        this.defaults = Objects.requireNonNull(defaults, "defaults must not be null");
    }

    public Path configFile() {
        return configFile;
    }

    @Override
    public BroadcastConfig load() throws IOException {
        ioLock.lock();
        try {
            if (Files.notExists(configFile)) {
                writeDefaultResourceAtomically();
            }
            YamlDocument document = parseExistingFile();
            return extractValidatedConfig(document);
        } finally {
            ioLock.unlock();
        }
    }

    @Override
    public BroadcastConfig reload() throws IOException {
        return load();
    }

    @Override
    public void save(BroadcastConfig config) throws IOException {
        Objects.requireNonNull(config, "config must not be null");
        ConfigValidator.validate(config);

        ioLock.lock();
        try {
            YamlDocument template = parseBundledTemplate();
            YamlDocument document = Files.exists(configFile) ? parseExistingFile() : template;

            applyConfigToDocument(document, template, config);
            writeBytesAtomically(document.dump().getBytes(StandardCharsets.UTF_8));
        } finally {
            ioLock.unlock();
        }
    }

    @Override
    public CompletableFuture<Void> saveAsync(BroadcastConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        ConfigValidator.validate(config);

        return CompletableFuture.runAsync(() -> {
            try {
                save(config);
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, asyncExecutor);
    }

    private YamlDocument parseExistingFile() throws IOException {
        if (Files.isDirectory(configFile)) {
            throw new IOException("Configuration path is a directory, not a file: " + configFile);
        }
        try (InputStream input = Files.newInputStream(configFile)) {
            return parseYamlStream(input, configFile.toString());
        }
    }

    private YamlDocument parseBundledTemplate() throws IOException {
        try (InputStream input = openDefaultResourceStream()) {
            return parseYamlStream(input, defaultConfigResource);
        }
    }

    static YamlDocument parseYamlStream(InputStream input, String sourceDescription) throws IOException {
        try {
            return YamlDocument.create(
                    input,
                    GENERAL_SETTINGS,
                    LOADER_SETTINGS,
                    DumperSettings.DEFAULT,
                    UpdaterSettings.DEFAULT
            );
        } catch (IOException exception) {
            throw new IOException("Failed to read YAML configuration from " + sourceDescription + ".", exception);
        } catch (RuntimeException exception) {
            throw new IOException(
                    "Malformed YAML syntax or structure in " + sourceDescription + ": " + exception.getMessage(),
                    exception
            );
        }
    }

    private BroadcastConfig extractValidatedConfig(YamlDocument document) {
        boolean broadcastEnabled = readBoolean(document, KEY_BROADCAST_ENABLED, defaults.broadcastEnabled());
        long broadcastIntervalMs = readLong(document, KEY_BROADCAST_DELAY_MS, defaults.broadcastIntervalMs());
        int serverPort = readServerPort(document, KEY_BROADCAST_PORT, defaults.serverPort());
        String multicastAddress = readString(document, KEY_MULTICAST_ADDRESS, defaults.multicastAddress());
        int multicastPort = readInt(document, KEY_MULTICAST_PORT, defaults.multicastPort());
        int ttl = readInt(document, KEY_TTL, defaults.ttl());
        String networkInterface = readString(document, KEY_NETWORK_INTERFACE, defaults.networkInterface());
        List<String> excludes = readStringList(document, KEY_NETWORK_INTERFACE_EXCLUDE, defaults.networkInterfaceExcludes());
        String motd = readString(document, KEY_MOTD, defaults.motd());
        boolean debug = readBoolean(document, KEY_DEBUG, defaults.debug());
        String language = readString(document, KEY_LANGUAGE, defaults.language());
        boolean metricsEnabled = readBoolean(document, KEY_METRICS_ENABLED, defaults.metricsEnabled());
        boolean updateCheck = readBoolean(document, KEY_UPDATE_CHECK, defaults.updateCheck());

        return new BroadcastConfig(
                broadcastEnabled,
                broadcastIntervalMs,
                serverPort,
                multicastAddress,
                multicastPort,
                ttl,
                networkInterface,
                excludes,
                motd,
                debug,
                language,
                metricsEnabled,
                updateCheck
        );
    }

    private static void applyConfigToDocument(YamlDocument document, YamlDocument template, BroadcastConfig config) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(KEY_LANGUAGE, config.language());
        values.put(KEY_DEBUG, config.debug());
        values.put(KEY_METRICS_ENABLED, config.metricsEnabled());
        values.put(KEY_UPDATE_CHECK, config.updateCheck());
        values.put(KEY_BROADCAST_ENABLED, config.broadcastEnabled());
        values.put(KEY_BROADCAST_DELAY_MS, config.broadcastIntervalMs());
        values.put(KEY_BROADCAST_PORT, config.serverPort());
        values.put(KEY_NETWORK_INTERFACE, config.networkInterface());
        values.put(KEY_NETWORK_INTERFACE_EXCLUDE, new ArrayList<>(config.networkInterfaceExcludes()));
        values.put(KEY_MOTD, config.motd());
        values.put(KEY_MULTICAST_ADDRESS, config.multicastAddress());
        values.put(KEY_MULTICAST_PORT, config.multicastPort());
        values.put(KEY_TTL, config.ttl());
        values.forEach((key, value) -> {
            if (template.contains(key) || document.contains(key)) {
                document.set(key, value);
            }
        });
    }

    private void writeDefaultResourceAtomically() throws IOException {
        byte[] bytes;
        try (InputStream input = openDefaultResourceStream()) {
            bytes = input.readAllBytes();
        }
        writeBytesAtomically(bytes);
    }

    private InputStream openDefaultResourceStream() throws IOException {
        InputStream input = YamlConfigStore.class.getResourceAsStream(defaultConfigResource);
        if (input == null) {
            ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
            String relative = defaultConfigResource.startsWith("/")
                    ? defaultConfigResource.substring(1)
                    : defaultConfigResource;
            if (contextClassLoader != null) {
                input = contextClassLoader.getResourceAsStream(relative);
            }
        }
        if (input == null) {
            throw new IOException("Bundled default configuration resource not found: " + defaultConfigResource);
        }
        return input;
    }

    private void writeBytesAtomically(byte[] content) throws IOException {
        Path absoluteTarget = configFile.toAbsolutePath();
        Path parentDir = absoluteTarget.getParent();
        if (parentDir == null) {
            throw new IOException("Configuration path has no parent directory: " + absoluteTarget);
        }
        Files.createDirectories(parentDir);

        Path tempFile = Files.createTempFile(parentDir, ".blbx-config-", ".yml.tmp");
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
                Files.move(
                        tempFile,
                        absoluteTarget,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, absoluteTarget, StandardCopyOption.REPLACE_EXISTING);
            }
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // Best-effort cleanup of temp file after failure; primary exception is propagated.
                }
            }
        }
    }

    static boolean readBoolean(YamlDocument document, String key, boolean defaultValue) {
        if (!document.contains(key)) {
            return defaultValue;
        }
        Object raw = document.get(key);
        if (raw == null) {
            throw new ConfigValidationException("Key '" + key + "' must be a boolean, got null.");
        }
        if (raw instanceof Boolean boolValue) {
            return boolValue;
        }
        throw new ConfigValidationException("Key '" + key + "' must be a boolean, got: " + raw);
    }

    static long readLong(YamlDocument document, String key, long defaultValue) {
        if (!document.contains(key)) {
            return defaultValue;
        }
        Object raw = document.get(key);
        if (raw instanceof Byte || raw instanceof Short || raw instanceof Integer || raw instanceof Long) {
            return ((Number) raw).longValue();
        }
        throw new ConfigValidationException("Key '" + key + "' must be an integer number, got: " + raw);
    }

    private static int readInt(YamlDocument document, String key, int defaultValue) {
        long value = readLong(document, key, defaultValue);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new ConfigValidationException("Key '" + key + "' exceeds 32-bit integer range: " + value);
        }
        return (int) value;
    }

    static int readServerPort(YamlDocument document, String key, int defaultValue) {
        if (!document.contains(key)) {
            return defaultValue;
        }
        Object raw = document.get(key);
        if (raw instanceof Byte || raw instanceof Short || raw instanceof Integer || raw instanceof Long) {
            long value = ((Number) raw).longValue();
            if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw new ConfigValidationException("Key '" + key + "' is out of range: " + value);
            }
            int port = (int) value;
            ConfigValidator.validateServerPort(port);
            return port;
        }
        if (raw instanceof String stringValue) {
            return ConfigValidator.parseServerPort(stringValue);
        }
        throw new ConfigValidationException("Key '" + key + "' must be an integer (0..65535) or 'auto', got: " + raw);
    }

    static String readString(YamlDocument document, String key, String defaultValue) {
        if (!document.contains(key)) {
            return defaultValue;
        }
        Object raw = document.get(key);
        if (raw instanceof String stringValue) {
            return stringValue;
        }
        throw new ConfigValidationException("Key '" + key + "' must be a string, got: " + raw);
    }

    static List<String> readStringList(YamlDocument document, String key, List<String> defaultValue) {
        if (!document.contains(key)) {
            return defaultValue;
        }
        Object raw = document.get(key);
        if (!(raw instanceof List<?> rawList)) {
            throw new ConfigValidationException("Key '" + key + "' must be a list of strings, got: " + raw);
        }
        List<String> result = new ArrayList<>(rawList.size());
        for (Object element : rawList) {
            if (element instanceof String stringElement) {
                result.add(stringElement);
            } else {
                throw new ConfigValidationException(
                        "Key '" + key + "' must contain only strings, found: " + element
                );
            }
        }
        return result;
    }
}
