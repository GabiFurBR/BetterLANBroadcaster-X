package com.betterlanbroadcasterx.core.admin;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.config.ConfigValidationException;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.diagnostics.DoctorReport;
import com.betterlanbroadcasterx.core.diagnostics.JvmLanProbe;
import com.betterlanbroadcasterx.core.diagnostics.LanDoctor;
import com.betterlanbroadcasterx.core.diagnostics.LanProbe;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.TranslationReloadResult;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterLifecycle;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelectionException;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Default implementation of {@link BlbxAdminService}.
 *
 * <p>Coordinates {@link BroadcasterLifecycle}, {@link ConfigStore}, {@link TranslationService},
 * and {@link NetworkInterfaceProvider} without exposing engine internals or blocking platform
 * main/region threads.</p>
 */
public final class DefaultBlbxAdminService implements BlbxAdminService {

    private final BroadcasterLifecycle lifecycle;
    private final ConfigStore configStore;
    private final NetworkInterfaceProvider interfaceProvider;
    private final NetworkInterfaceSelector interfaceSelector;
    private final TranslationService translationService;
    private final BlbxLogger logger;
    private final Executor asyncExecutor;
    private final String version;
    private final LanDoctor doctor;
    private final AtomicBoolean doctorRunning = new AtomicBoolean();

    private final AtomicReference<BroadcastConfig> currentConfigRef;
    private final AtomicReference<TranslationReloadResult> lastTranslationReloadRef = new AtomicReference<>();
    private final AtomicReference<CompletableFuture<Void>> mutationTail =
            new AtomicReference<>(CompletableFuture.completedFuture(null));
    private volatile Consumer<BroadcastConfig> configListener = config -> { };

    public DefaultBlbxAdminService(
            BroadcasterLifecycle lifecycle,
            ConfigStore configStore,
            NetworkInterfaceProvider interfaceProvider,
            TranslationService translationService,
            BlbxLogger logger,
            BroadcastConfig initialConfig,
            String version
    ) {
        this(
                lifecycle,
                configStore,
                interfaceProvider,
                new NetworkInterfaceSelector(),
                translationService,
                logger,
                ForkJoinPool.commonPool(),
                initialConfig,
                version
        );
    }

    public DefaultBlbxAdminService(
            BroadcasterLifecycle lifecycle,
            ConfigStore configStore,
            NetworkInterfaceProvider interfaceProvider,
            NetworkInterfaceSelector interfaceSelector,
            TranslationService translationService,
            BlbxLogger logger,
            Executor asyncExecutor,
            BroadcastConfig initialConfig,
            String version
    ) {
        this(
                lifecycle,
                configStore,
                interfaceProvider,
                interfaceSelector,
                translationService,
                logger,
                asyncExecutor,
                initialConfig,
                version,
                new JvmLanProbe(logger, () -> lifecycle.state() == BroadcasterState.SHUTDOWN)
        );
    }

    public DefaultBlbxAdminService(
            BroadcasterLifecycle lifecycle,
            ConfigStore configStore,
            NetworkInterfaceProvider interfaceProvider,
            NetworkInterfaceSelector interfaceSelector,
            TranslationService translationService,
            BlbxLogger logger,
            Executor asyncExecutor,
            BroadcastConfig initialConfig,
            String version,
            LanProbe lanProbe
    ) {
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle must not be null");
        this.configStore = Objects.requireNonNull(configStore, "configStore must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.interfaceSelector = Objects.requireNonNull(interfaceSelector, "interfaceSelector must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.asyncExecutor = Objects.requireNonNull(asyncExecutor, "asyncExecutor must not be null");
        Objects.requireNonNull(initialConfig, "initialConfig must not be null");
        ConfigValidator.validate(initialConfig);
        this.currentConfigRef = new AtomicReference<>(initialConfig);
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be null or blank.");
        }
        this.version = version.trim();
        this.doctor = new LanDoctor(lanProbe, logger);
        syncLocaleFromConfig(initialConfig);
    }

    @Override
    public String version() {
        return version;
    }

    @Override
    public BroadcastConfig currentConfig() {
        return currentConfigRef.get();
    }

    @Override
    public BroadcasterStatus broadcasterStatus() {
        return lifecycle.status();
    }

    @Override
    public SupportedLocale activeLocale() {
        return translationService.activeLocale();
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcasterStatus>> startBroadcasting() {
        return enqueueMutation(this::startBroadcastingInternal);
    }

    private CompletableFuture<AdminOperationResult<BroadcasterStatus>> startBroadcastingInternal() {
        BroadcasterState state = lifecycle.state();
        if (state == BroadcasterState.RUNNING || state == BroadcasterState.STARTING) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure("command.start.already_running", Map.of(), null)
            );
        }

        BroadcastConfig previous = currentConfigRef.get();
        BroadcastConfig enabledConfig = previous.toBuilder().broadcastEnabled(true).build();

        return lifecycle.start(enabledConfig)
                .thenCompose(ignored -> configStore.saveAsync(enabledConfig)
                        .handle((saved, saveError) -> {
                            if (saveError != null) {
                                Throwable cause = unwrap(saveError);
                                String detail = messageOf(cause);
                                logger.error("Broadcast started but failed to persist broadcast-enabled=true.", cause);
                                return AdminOperationResult.<BroadcasterStatus>failure("config.save_failed", detail);
                            }
                            publishConfig(enabledConfig);
                            return AdminOperationResult.ok("command.start.success", lifecycle.status());
                        }))
                .exceptionally(startError -> {
                    Throwable cause = unwrap(startError);
                    String detail = messageOf(cause);
                    logger.warn("Failed to start LAN broadcasting: " + detail, cause);
                    return AdminOperationResult.failure("command.start.failed", detail);
                });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcasterStatus>> stopBroadcasting() {
        return enqueueMutation(this::stopBroadcastingInternal);
    }

    private CompletableFuture<AdminOperationResult<BroadcasterStatus>> stopBroadcastingInternal() {
        BroadcasterState currentState = lifecycle.state();
        if (currentState == BroadcasterState.STOPPED || currentState == BroadcasterState.SHUTDOWN) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure("command.stop.already_stopped", Map.of(), null)
            );
        }

        BroadcastConfig previous = currentConfigRef.get();
        BroadcastConfig disabledConfig = previous.toBuilder().broadcastEnabled(false).build();

        return lifecycle.stop()
                .thenCompose(ignored -> configStore.saveAsync(disabledConfig)
                        .handle((saved, saveError) -> {
                            if (saveError != null) {
                                Throwable cause = unwrap(saveError);
                                String detail = messageOf(cause);
                                logger.error("Broadcast stopped but failed to persist broadcast-enabled=false.", cause);
                                return AdminOperationResult.<BroadcasterStatus>failure("config.save_failed", detail);
                            }
                            publishConfig(disabledConfig);
                            return AdminOperationResult.ok("command.stop.success", lifecycle.status());
                        }))
                .exceptionally(stopError -> {
                    Throwable cause = unwrap(stopError);
                    String detail = messageOf(cause);
                    logger.warn("Failed to stop LAN broadcasting: " + detail, cause);
                    return AdminOperationResult.failure("command.stop.failed", detail);
                });
    }

    @Override
    public CompletableFuture<AdminOperationResult<AdminDiagnostics>> reloadAll() {
        return enqueueMutation(this::reloadAllInternal);
    }

    private CompletableFuture<AdminOperationResult<AdminDiagnostics>> reloadAllInternal() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                BroadcastConfig reloadedConfig = configStore.reload();
                ConfigValidator.validate(reloadedConfig);
                return reloadedConfig;
            } catch (IOException | ConfigValidationException exception) {
                throw new CompletionException(exception);
            }
        }, asyncExecutor).thenCompose(reloadedConfig -> {
            BroadcasterState state = lifecycle.state();
            CompletableFuture<Void> reconcileFuture;
            if (reloadedConfig.broadcastEnabled()) {
                reconcileFuture = state == BroadcasterState.RUNNING
                        ? lifecycle.reconfigure(reloadedConfig)
                        : startBroadcast(reloadedConfig);
            } else {
                reconcileFuture = (state == BroadcasterState.RUNNING || state == BroadcasterState.FAILED)
                        ? lifecycle.stop()
                        : CompletableFuture.completedFuture(null);
            }

            return reconcileFuture.thenApply(ignored -> {
                TranslationReloadResult translationResult = translationService.reload();
                lastTranslationReloadRef.set(translationResult);
                publishConfig(reloadedConfig);
                syncLocaleFromConfig(reloadedConfig);
                AdminDiagnostics diagnostics = new AdminDiagnostics(
                        reloadedConfig,
                        lifecycle.status(),
                        null,
                        translationService.activeLocale(),
                        version,
                        translationResult
                );
                if (translationResult.hasErrors()) {
                    return AdminOperationResult.ok(
                            "command.reload.success_with_warnings",
                            Map.of("count", Integer.toString(translationResult.externalErrors().size())),
                            diagnostics
                    );
                }
                return AdminOperationResult.ok("command.reload.success", diagnostics);
            });
        }).exceptionally(error -> {
            Throwable cause = unwrap(error);
            String detail = messageOf(cause);
            logger.warn("Configuration reload aborted without partial application: " + detail, cause);
            return AdminOperationResult.failure("command.reload.failed", detail);
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> applyConfig(BroadcastConfig candidate) {
        return enqueueMutation(() -> applyConfigInternal(candidate));
    }

    private CompletableFuture<AdminOperationResult<BroadcastConfig>> applyConfigInternal(BroadcastConfig candidate) {
        if (candidate == null) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure(
                            "config.invalid_value",
                            Map.of("key", "config", "error", "Configuration must not be null."),
                            "Configuration must not be null."
                    )
            );
        }
        try {
            ConfigValidator.validate(candidate);
        } catch (ConfigValidationException exception) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure(
                            "config.invalid_value",
                            Map.of("key", "config", "error", messageOf(exception)),
                            messageOf(exception)
                    )
            );
        }

        CompletableFuture<Void> runtimeUpdate;
        BroadcasterState state = lifecycle.state();
        if (candidate.broadcastEnabled() && state == BroadcasterState.RUNNING) {
            runtimeUpdate = lifecycle.reconfigure(candidate);
        } else if (candidate.broadcastEnabled() && state != BroadcasterState.RUNNING && state != BroadcasterState.SHUTDOWN) {
            runtimeUpdate = startBroadcast(candidate);
        } else if (!candidate.broadcastEnabled() && (state == BroadcasterState.RUNNING || state == BroadcasterState.FAILED)) {
            runtimeUpdate = lifecycle.stop();
        } else {
            runtimeUpdate = CompletableFuture.completedFuture(null);
        }

        return runtimeUpdate
                .thenCompose(ignored -> configStore.saveAsync(candidate))
                .thenApply(ignored -> {
                    publishConfig(candidate);
                    syncLocaleFromConfig(candidate);
                    return AdminOperationResult.ok("config.saved", candidate);
                })
                .exceptionally(error -> {
                    Throwable cause = unwrap(error);
                    String detail = messageOf(cause);
                    logger.warn("Rejected configuration update without partial application: " + detail, cause);
                    return AdminOperationResult.failure("config.save_failed", detail);
                });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> updateConfig(
            String settingKey,
            UnaryOperator<BroadcastConfig.Builder> mutator
    ) {
        Objects.requireNonNull(mutator, "mutator must not be null");
        String safeKey = (settingKey == null || settingKey.isBlank()) ? "config" : settingKey;

        return enqueueMutation(() -> {
            BroadcastConfig candidate;
            try {
                BroadcastConfig.Builder builder = currentConfigRef.get().toBuilder();
                candidate = mutator.apply(builder).build();
            } catch (ConfigValidationException | IllegalArgumentException exception) {
                String detail = messageOf(exception);
                return CompletableFuture.completedFuture(
                        AdminOperationResult.failure(
                                "config.invalid_value",
                                Map.of("key", safeKey, "error", detail),
                                detail
                        )
                );
            }
            return applyConfigInternal(candidate);
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> selectInterface(String selector) {
        if (selector == null || ConfigValidator.AUTO_VALUE.equalsIgnoreCase(selector.trim())) {
            return updateConfig("network-interface", builder -> builder.networkInterface(ConfigValidator.AUTO_VALUE));
        }
        // While the network is down the engine accepts any name and keeps retrying, so check it here.
        return inspectInterfaces().thenCompose(result -> {
            if (!result.success()) {
                return CompletableFuture.completedFuture(
                        AdminOperationResult.failure(result.messageKey(), result.messageArgs(), result.errorDetail())
                );
            }
            if (result.value().discovered().stream().noneMatch(nic -> nic.matchesSelector(selector))) {
                return CompletableFuture.completedFuture(AdminOperationResult.failure(
                        "network.interface_not_found",
                        Map.of("interface", selector),
                        "Network interface not found: " + selector
                ));
            }
            return updateConfig("network-interface", builder -> builder.networkInterface(selector));
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> addInterfaceExclusion(String entry) {
        if (entry == null || entry.isBlank()) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure(
                            "config.invalid_value",
                            Map.of("key", "network-interface-exclude", "error", "Exclusion entry must not be blank."),
                            "Exclusion entry must not be blank."
                    )
            );
        }
        return updateConfig("network-interface-exclude", builder -> {
            List<String> updated = new ArrayList<>(currentConfigRef.get().networkInterfaceExcludes());
            updated.add(entry.trim());
            return builder.networkInterfaceExcludes(updated);
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> removeInterfaceExclusion(String entry) {
        if (entry == null || entry.isBlank()) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure(
                            "config.invalid_value",
                            Map.of("key", "network-interface-exclude", "error", "Exclusion entry must not be blank."),
                            "Exclusion entry must not be blank."
                    )
            );
        }
        String trimmed = entry.trim();
        return updateConfig("network-interface-exclude", builder -> {
            List<String> updated = new ArrayList<>();
            for (String existing : currentConfigRef.get().networkInterfaceExcludes()) {
                if (!existing.equalsIgnoreCase(trimmed)) {
                    updated.add(existing);
                }
            }
            return builder.networkInterfaceExcludes(updated);
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<BroadcastConfig>> selectLanguage(String localeTag) {
        return enqueueMutation(() -> selectLanguageInternal(localeTag));
    }

    private CompletableFuture<AdminOperationResult<BroadcastConfig>> selectLanguageInternal(String localeTag) {
        Optional<SupportedLocale> parsed = SupportedLocale.parse(localeTag);
        if (parsed.isEmpty()) {
            String display = localeTag == null ? "" : localeTag;
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure(
                            "config.unsupported_locale",
                            Map.of("locale", display),
                            "Unsupported locale: " + display
                    )
            );
        }
        SupportedLocale locale = parsed.get();
        BroadcastConfig candidate = currentConfigRef.get().toBuilder().language(locale.code()).build();
        return configStore.saveAsync(candidate)
                .thenApply(ignored -> {
                    publishConfig(candidate);
                    translationService.setActiveLocale(locale);
                    return AdminOperationResult.ok(
                            "config.language_updated",
                            Map.of("locale", locale.code()),
                            candidate
                    );
                })
                .exceptionally(error -> {
                    Throwable cause = unwrap(error);
                    return AdminOperationResult.failure("config.save_failed", messageOf(cause));
                });
    }

    @Override
    public CompletableFuture<AdminOperationResult<InterfaceDiagnostics>> inspectInterfaces() {
        BroadcastConfig config = currentConfigRef.get();
        return CompletableFuture.supplyAsync(() -> inspectInterfaces(config), asyncExecutor);
    }

    private AdminOperationResult<InterfaceDiagnostics> inspectInterfaces(BroadcastConfig config) {
        try {
            List<NetworkInterfaceDescriptor> discovered = interfaceProvider.listInterfaces();
            List<NetworkInterfaceDescriptor> excluded = new ArrayList<>();
            for (NetworkInterfaceDescriptor nic : discovered) {
                if (interfaceSelector.isExcluded(nic, config.networkInterfaceExcludes())) {
                    excluded.add(nic);
                }
            }

            List<NetworkInterfaceDescriptor> selected = List.of();
            String selectionError = null;
            try {
                selected = interfaceSelector.select(
                        discovered,
                        config.networkInterface(),
                        config.networkInterfaceExcludes()
                );
            } catch (NetworkInterfaceSelectionException exception) {
                selectionError = exception.getMessage();
            }

            InterfaceDiagnostics diagnostics = new InterfaceDiagnostics(
                    discovered,
                    selected,
                    excluded,
                    selectionError
            );
            return AdminOperationResult.ok("command.interfaces.title", diagnostics);
        } catch (IOException exception) {
            String detail = messageOf(exception);
            logger.warn("Failed to enumerate host network interfaces: " + detail, exception);
            return AdminOperationResult.failure("network.broadcast_failure", detail);
        }
    }

    @Override
    public CompletableFuture<AdminOperationResult<AdminDiagnostics>> diagnostics() {
        return inspectInterfaces().thenApply(interfaceResult -> {
            InterfaceDiagnostics ifaceDiag = interfaceResult.success()
                    ? interfaceResult.value()
                    : new InterfaceDiagnostics(List.of(), List.of(), List.of(), interfaceResult.errorDetail());
            AdminDiagnostics snapshot = new AdminDiagnostics(
                    currentConfigRef.get(),
                    lifecycle.status(),
                    ifaceDiag,
                    translationService.activeLocale(),
                    version,
                    lastTranslationReloadRef.get()
            );
            return AdminOperationResult.ok("command.status.title", snapshot);
        });
    }

    @Override
    public CompletableFuture<AdminOperationResult<DoctorReport>> runDoctor() {
        if (!doctorRunning.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(
                    AdminOperationResult.failure("command.doctor.already_running", Map.of(), null)
            );
        }
        CompletableFuture<AdminOperationResult<DoctorReport>> future = new CompletableFuture<>();
        // Never use asyncExecutor here: it also sends the announcements that the doctor waits for.
        Thread worker = new Thread(() -> {
            try {
                AdminOperationResult<DoctorReport> result;
                try {
                    result = diagnoseLan();
                } finally {
                    doctorRunning.set(false);
                }
                // After a shutdown there is nobody left to read the report.
                if (lifecycle.state() != BroadcasterState.SHUTDOWN) {
                    future.complete(result);
                }
            } catch (RuntimeException exception) {
                future.completeExceptionally(exception);
            }
        }, "BLBX-Doctor");
        worker.setDaemon(true);
        worker.start();
        return future;
    }

    private AdminOperationResult<DoctorReport> diagnoseLan() {
        BroadcastConfig config = currentConfigRef.get();
        AdminOperationResult<InterfaceDiagnostics> interfaces = inspectInterfaces(config);
        if (!interfaces.success()) {
            return AdminOperationResult.failure(
                    interfaces.messageKey(), interfaces.messageArgs(), interfaces.errorDetail());
        }
        return AdminOperationResult.ok(
                "command.doctor.title",
                doctor.diagnose(config, lifecycle.status(), interfaces.value())
        );
    }

    /**
     * Serializes state-mutating administrative operations without blocking caller threads,
     * eliminating lost updates between concurrent commands, reloads, and Control Panel actions.
     */
    private <T> CompletableFuture<T> enqueueMutation(Supplier<CompletableFuture<T>> operation) {
        CompletableFuture<Void> gate = new CompletableFuture<>();
        CompletableFuture<Void> previous = mutationTail.getAndSet(gate);
        CompletableFuture<T> result = previous.handle((ignored, error) -> null)
                .thenCompose(ignored -> {
                    try {
                        CompletableFuture<T> future = operation.get();
                        return future != null ? future : CompletableFuture.completedFuture(null);
                    } catch (Throwable throwable) {
                        return CompletableFuture.failedFuture(throwable);
                    }
                });
        result.whenComplete((ignored, error) -> gate.complete(null));
        return result;
    }

    /**
     * Registers the callback invoked after a configuration change has been applied successfully.
     */
    public void onConfigChanged(Consumer<BroadcastConfig> listener) {
        this.configListener = Objects.requireNonNull(listener, "listener must not be null");
    }

    /**
     * If broadcasting was already enabled but is down (for example, no network yet), new settings must
     * still be saved and used by the next attempt. Only explicitly enabling it reports a start failure.
     */
    private CompletableFuture<Void> startBroadcast(BroadcastConfig config) {
        return currentConfigRef.get().broadcastEnabled()
                ? lifecycle.startWithRetry(config)
                : lifecycle.start(config);
    }

    private void publishConfig(BroadcastConfig config) {
        currentConfigRef.set(config);
        configListener.accept(config);
    }

    private void syncLocaleFromConfig(BroadcastConfig config) {
        SupportedLocale resolved = SupportedLocale.resolveConfigured(config.language());
        translationService.setActiveLocale(resolved);
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String messageOf(Throwable throwable) {
        return throwable.getMessage() != null ? throwable.getMessage() : throwable.getClass().getSimpleName();
    }
}
