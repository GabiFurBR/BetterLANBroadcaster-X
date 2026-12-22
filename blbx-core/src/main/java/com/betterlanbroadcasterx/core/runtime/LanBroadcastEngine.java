package com.betterlanbroadcasterx.core.runtime;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterLifecycle;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterStateMachine;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.protocol.LanBroadcastPacket;
import com.betterlanbroadcasterx.core.protocol.LanDiscoveryProtocol;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.placeholder.ServerStatusProvider;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * Core IPv4 multicast broadcasting engine implementing {@link BroadcasterLifecycle}.
 *
 * <p>Concurrency model:</p>
 * <ul>
 *   <li>All lifecycle transitions ({@code start}, {@code reconfigure}, {@code stop}, {@code shutdown})
 *       and periodic broadcast ticks are serialized onto the configured {@link BlbxScheduler},
 *       eliminating shared locks during blocking network I/O or OS interface enumeration.</li>
 *   <li>{@link #state()} and {@link #status()} are completely lock-free, reading atomic snapshots.</li>
 *   <li>Transient send failures trigger throttled interface recovery without tight retry loops or
 *       destroying healthy channels if replacement fails.</li>
 *   <li>While running, the selected interfaces are periodically compared with the host so adapters that
 *       appear, return, or change address (Wi-Fi, VPN, DHCP) join the broadcast without a restart.</li>
 * </ul>
 */
public final class LanBroadcastEngine implements BroadcasterLifecycle {

    public static final long DEFAULT_RECOVERY_THROTTLE_NANOS = TimeUnit.SECONDS.toNanos(5);
    public static final long DEFAULT_FAILURE_LOG_THROTTLE_NANOS = TimeUnit.SECONDS.toNanos(10);
    public static final long DEFAULT_DEBUG_LOG_THROTTLE_NANOS = TimeUnit.SECONDS.toNanos(5);
    static final Duration START_RETRY_INTERVAL = Duration.ofSeconds(10);
    static final long INTERFACE_REFRESH_NANOS = TimeUnit.SECONDS.toNanos(15);

    private final LanPacketCodec codec;
    private final NetworkInterfaceProvider interfaceProvider;
    private final NetworkInterfaceSelector interfaceSelector;
    private final MulticastTransport transport;
    private final ServerStatusProvider serverStatusProvider;
    private final PlaceholderResolver placeholderResolver;
    private final BlbxScheduler scheduler;
    private final boolean ownsScheduler;
    private final BlbxLogger logger;
    private final LongSupplier nanoClock;
    private final LongSupplier epochMillisClock;
    private final long recoveryThrottleNanos;
    private final long failureLogThrottleNanos;
    private final long debugLogThrottleNanos;

    private final BroadcasterStateMachine stateMachine = new BroadcasterStateMachine();
    private final AtomicReference<BroadcasterStatus> statusRef = new AtomicReference<>(BroadcasterStatus.initial());

    // Accessed exclusively by serialized tasks running on the scheduler.
    private BroadcastConfig activeConfig = BroadcastConfig.defaults();
    private int advertisedPort;
    private boolean acceptsIpv6;
    private ScheduledTaskHandle periodicTask;
    private ScheduledTaskHandle startRetryTask;
    private Map<String, Set<String>> selectedInterfaces = Map.of();
    private long lastInterfaceCheckNanos;
    private long cycles;
    private long packetsSent;
    private long packetsFailed;
    private long lastSuccessEpochMillis;
    private String lastError;

    private int cachedOnline = Integer.MIN_VALUE;
    private int cachedMax = Integer.MIN_VALUE;
    private int cachedPort = Integer.MIN_VALUE;
    private String cachedMotdTemplate;
    private byte[] cachedPayload;

    private boolean hasAttemptedRecovery;
    private long lastRecoveryAttemptNanos;
    private boolean hasLoggedFailure;
    private long lastFailureLogNanos;
    private boolean hasLoggedDebug;
    private long lastDebugLogNanos;

    public LanBroadcastEngine(
            NetworkInterfaceProvider interfaceProvider,
            MulticastTransport transport,
            ServerStatusProvider serverStatusProvider,
            BlbxLogger logger
    ) {
        this(
                new LanPacketCodec(),
                interfaceProvider,
                new NetworkInterfaceSelector(),
                transport,
                serverStatusProvider,
                new CorePlaceholderResolver(),
                new DefaultBlbxScheduler(),
                true,
                logger,
                System::nanoTime,
                System::currentTimeMillis,
                DEFAULT_RECOVERY_THROTTLE_NANOS,
                DEFAULT_FAILURE_LOG_THROTTLE_NANOS,
                DEFAULT_DEBUG_LOG_THROTTLE_NANOS
        );
    }

    public LanBroadcastEngine(
            LanPacketCodec codec,
            NetworkInterfaceProvider interfaceProvider,
            NetworkInterfaceSelector interfaceSelector,
            MulticastTransport transport,
            ServerStatusProvider serverStatusProvider,
            PlaceholderResolver placeholderResolver,
            BlbxScheduler scheduler,
            boolean ownsScheduler,
            BlbxLogger logger,
            LongSupplier nanoClock,
            LongSupplier epochMillisClock,
            long recoveryThrottleNanos,
            long failureLogThrottleNanos,
            long debugLogThrottleNanos
    ) {
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.interfaceSelector = Objects.requireNonNull(interfaceSelector, "interfaceSelector must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.serverStatusProvider = Objects.requireNonNull(serverStatusProvider, "serverStatusProvider must not be null");
        this.placeholderResolver = Objects.requireNonNull(placeholderResolver, "placeholderResolver must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.ownsScheduler = ownsScheduler;
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock must not be null");
        this.epochMillisClock = Objects.requireNonNull(epochMillisClock, "epochMillisClock must not be null");
        if (recoveryThrottleNanos < 0 || failureLogThrottleNanos < 0 || debugLogThrottleNanos < 0) {
            throw new IllegalArgumentException("Throttle durations must not be negative.");
        }
        this.recoveryThrottleNanos = recoveryThrottleNanos;
        this.failureLogThrottleNanos = failureLogThrottleNanos;
        this.debugLogThrottleNanos = debugLogThrottleNanos;
    }

    @Override
    public CompletableFuture<Void> start(BroadcastConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        return submitSerialized(() -> startInternal(config));
    }

    @Override
    public CompletableFuture<Void> startWithRetry(BroadcastConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        return submitSerialized(() -> {
            if (stateMachine.current() == BroadcasterState.RUNNING) {
                reconfigureInternal(config);
                return;
            }
            try {
                startInternal(config);
            } catch (IOException | RuntimeException exception) {
                if (stateMachine.current() == BroadcasterState.SHUTDOWN) {
                    throw exception;
                }
                scheduleStartRetry(config);
                logger.warn("LAN broadcast could not start yet and will be retried every "
                        + START_RETRY_INTERVAL.toSeconds() + " seconds. Reason: " + describe(exception));
            }
        });
    }

    @Override
    public CompletableFuture<Void> reconfigure(BroadcastConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        return submitSerialized(() -> reconfigureInternal(config));
    }

    @Override
    public CompletableFuture<Void> stop() {
        return submitSerialized(this::stopInternal);
    }

    @Override
    public CompletableFuture<Void> shutdown() {
        CompletableFuture<Void> cleanupFuture = new CompletableFuture<>();
        try {
            scheduler.runAsync(() -> {
                try {
                    shutdownInternal();
                    cleanupFuture.complete(null);
                } catch (Throwable throwable) {
                    cleanupFuture.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException rejected) {
            try {
                shutdownInternal();
                cleanupFuture.complete(null);
            } catch (Throwable throwable) {
                cleanupFuture.completeExceptionally(throwable);
            }
        }

        if (!ownsScheduler) {
            return cleanupFuture;
        }
        return cleanupFuture.handleAsync((ignored, error) -> {
            scheduler.close();
            if (error != null) {
                if (error instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw new IllegalStateException("Error during broadcaster shutdown.", error);
            }
            return null;
        });
    }

    @Override
    public BroadcasterState state() {
        return stateMachine.current();
    }

    @Override
    public BroadcasterStatus status() {
        return statusRef.get();
    }

    /**
     * Triggers one broadcast cycle directly on the caller's thread when in {@link BroadcasterState#RUNNING}.
     * Package-private hook useful for deterministic unit testing without wall-clock sleeps.
     */
    void executeBroadcastCycle() {
        broadcastTick();
    }

    private CompletableFuture<Void> submitSerialized(CheckedAction action) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            scheduler.runAsync(() -> {
                try {
                    action.run();
                    future.complete(null);
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException exception) {
            future.completeExceptionally(new IllegalStateException("Broadcaster scheduler is closed.", exception));
        }
        return future;
    }

    private void startInternal(BroadcastConfig config) throws IOException {
        BroadcasterState current = stateMachine.current();
        if (current == BroadcasterState.SHUTDOWN) {
            throw new IllegalStateException("Broadcaster has been shut down and cannot be restarted.");
        }
        if (current == BroadcasterState.RUNNING) {
            return;
        }

        stateMachine.transitionTo(BroadcasterState.STARTING);
        publishStatus();

            boolean transportOpened = false;
            try {
                int resolvedPort = resolveAdvertisedPort(config);
                openInterfaces(config, selectInterfaces(config));
                transportOpened = true;
                activeConfig = config;
                advertisedPort = resolvedPort;
                acceptsIpv6 = serverStatusProvider.acceptsIpv6();
                lastError = null;
                hasAttemptedRecovery = false;
                invalidatePayloadCache();

                stateMachine.transitionTo(BroadcasterState.RUNNING);
                schedulePeriodicTask(config.broadcastIntervalMs());
                cancelStartRetry();
                publishStatus();

                if (config.debug()) {
                    logger.info("[DEBUG] Broadcaster started on port " + resolvedPort
                            + " using " + transport.activeInterfaces().size() + " interface(s).");
                }
            } catch (IOException | RuntimeException exception) {
                cancelPeriodicTask();
                if (transportOpened) {
                    closeTransportSafely();
                }
                lastError = exception.getMessage();
                BroadcasterState currentAfterFailure = stateMachine.current();
                if (currentAfterFailure == BroadcasterState.STARTING || currentAfterFailure == BroadcasterState.RUNNING) {
                    stateMachine.transitionTo(BroadcasterState.FAILED);
                }
                publishStatus();
                throw exception;
            }
    }

    private void reconfigureInternal(BroadcastConfig newConfig) throws IOException {
        BroadcasterState current = stateMachine.current();
        if (current == BroadcasterState.SHUTDOWN) {
            throw new IllegalStateException("Broadcaster has been shut down and cannot be reconfigured.");
        }

        if (current != BroadcasterState.RUNNING) {
            activeConfig = newConfig;
            invalidatePayloadCache();
            publishStatus();
            return;
        }

        int resolvedPort = resolveAdvertisedPort(newConfig);
        boolean networkChanged = isNetworkConfigChanged(activeConfig, newConfig);
        boolean intervalChanged = activeConfig.broadcastIntervalMs() != newConfig.broadcastIntervalMs();

        if (networkChanged || transport.activeInterfaces().isEmpty()) {
            // Transport replaces channels atomically only if opening the new set succeeds.
            openInterfaces(newConfig, selectInterfaces(newConfig));
            hasAttemptedRecovery = false;
        }

        activeConfig = newConfig;
        advertisedPort = resolvedPort;
        acceptsIpv6 = serverStatusProvider.acceptsIpv6();
        lastError = null;
        invalidatePayloadCache();

        if (intervalChanged) {
            schedulePeriodicTask(newConfig.broadcastIntervalMs());
        }
        publishStatus();
    }

    private void stopInternal() throws IOException {
        cancelStartRetry();
        BroadcasterState current = stateMachine.current();
        if (current == BroadcasterState.STOPPED || current == BroadcasterState.SHUTDOWN) {
            return;
        }

        if (current == BroadcasterState.FAILED) {
            cancelPeriodicTask();
            closeTransportSafely();
            stateMachine.transitionTo(BroadcasterState.STOPPED);
            publishStatus();
            return;
        }

        stateMachine.transitionTo(BroadcasterState.STOPPING);
        cancelPeriodicTask();
        invalidatePayloadCache();
        try {
            transport.close();
        } finally {
            if (stateMachine.current() == BroadcasterState.STOPPING) {
                stateMachine.transitionTo(BroadcasterState.STOPPED);
            }
            publishStatus();
        }
    }

    private void shutdownInternal() throws IOException {
        boolean transitioned = stateMachine.markShutdown();
        cancelStartRetry();
        cancelPeriodicTask();
        try {
            transport.close();
        } finally {
            if (transitioned) {
                publishStatus();
            }
        }
    }

    private void broadcastTick() {
        if (stateMachine.current() != BroadcasterState.RUNNING) {
            return;
        }

        cycles++;
        boolean hadFailure = false;

        try {
            PlaceholderContext context = serverStatusProvider.placeholderContext();
            byte[] payload = resolvePayload(context);
            if (payload == null) {
                publishStatus();
                return;
            }
            MulticastTransport.SendResult result = transport.sendAll(payload, acceptsIpv6);

            packetsSent += result.sentCount();
            packetsFailed += result.failedCount();

            if (result.anySucceeded()) {
                lastSuccessEpochMillis = epochMillisClock.getAsLong();
                if (!result.anyFailed()) {
                    lastError = null;
                }
            }
            if (result.anyFailed()) {
                hadFailure = true;
                lastError = "Failed to send multicast datagram on " + result.failedCount() + " interface(s).";
            }

            maybeLogDebugSummary(payload.length, context);
        } catch (IOException | RuntimeException exception) {
            packetsFailed++;
            hadFailure = true;
            lastError = exception.getMessage() != null ? exception.getMessage() : exception.getClass().getSimpleName();
            logRateLimitedFailure("Unexpected LAN broadcast cycle failure.", exception);
        }

        if (hadFailure) {
            maybeRecoverInterfaces();
        } else {
            maybeRefreshInterfaces();
        }

        publishStatus();
    }

    /**
     * @return the datagram to send, or {@code null} while the MOTD is not known yet
     */
    private byte[] resolvePayload(PlaceholderContext context) {
        String template = activeConfig.motd();
        if (cachedPayload != null
                && !placeholderResolver.isDynamic(template)
                && cachedOnline == context.onlinePlayers()
                && cachedMax == context.maxPlayers()
                && cachedPort == advertisedPort
                && Objects.equals(cachedMotdTemplate, template)) {
            return cachedPayload;
        }

        String resolvedMotd = placeholderResolver.resolve(template, context);
        if (resolvedMotd == null) {
            return null;
        }
        byte[] encoded = codec.encode(new LanBroadcastPacket(resolvedMotd, advertisedPort));

        cachedOnline = context.onlinePlayers();
        cachedMax = context.maxPlayers();
        cachedPort = advertisedPort;
        cachedMotdTemplate = template;
        cachedPayload = encoded;
        return encoded;
    }

    private void maybeRecoverInterfaces() {
        if (stateMachine.current() != BroadcasterState.RUNNING) {
            return;
        }

        long now = nanoClock.getAsLong();
        if (hasAttemptedRecovery && (now - lastRecoveryAttemptNanos) < recoveryThrottleNanos) {
            return;
        }
        hasAttemptedRecovery = true;
        lastRecoveryAttemptNanos = now;

        try {
            openInterfaces(activeConfig, selectInterfaces(activeConfig));
            if (activeConfig.debug()) {
                logger.info("[DEBUG] Recovered multicast interfaces: "
                        + transport.activeInterfaces().size() + " active.");
            }
        } catch (IOException | RuntimeException exception) {
            lastError = exception.getMessage();
            logRateLimitedFailure("Throttled multicast interface recovery failed.", exception);
        }
    }

    /**
     * Picks up adapters that appeared, returned, or changed address while sends were succeeding. Without
     * this check only send failures would trigger a new selection, so new adapters would never be used.
     */
    private void maybeRefreshInterfaces() {
        long now = nanoClock.getAsLong();
        if ((now - lastInterfaceCheckNanos) < INTERFACE_REFRESH_NANOS) {
            return;
        }
        lastInterfaceCheckNanos = now;

        try {
            List<NetworkInterfaceDescriptor> selected = selectInterfaces(activeConfig);
            if (snapshotOf(selected).equals(selectedInterfaces)) {
                return;
            }
            openInterfaces(activeConfig, selected);
            logger.info("Network interfaces changed. LAN broadcast now uses: " + describeActiveInterfaces());
        } catch (IOException | RuntimeException exception) {
            // Keep the current channels, but forget the snapshot so returning adapters are reopened.
            selectedInterfaces = Map.of();
            if (activeConfig.debug()) {
                logger.info("[DEBUG] Network interface refresh skipped: " + describe(exception));
            }
        }
    }

    private List<NetworkInterfaceDescriptor> selectInterfaces(BroadcastConfig config) throws IOException {
        return interfaceSelector.select(
                interfaceProvider.listInterfaces(),
                config.networkInterface(),
                config.networkInterfaceExcludes()
        );
    }

    private void openInterfaces(BroadcastConfig config, List<NetworkInterfaceDescriptor> selected) throws IOException {
        transport.open(config, selected);
        selectedInterfaces = snapshotOf(selected);
        lastInterfaceCheckNanos = nanoClock.getAsLong();
    }

    private static Map<String, Set<String>> snapshotOf(List<NetworkInterfaceDescriptor> interfaces) {
        Map<String, Set<String>> snapshot = new HashMap<>();
        for (NetworkInterfaceDescriptor descriptor : interfaces) {
            snapshot.put(descriptor.name(), Set.copyOf(descriptor.ipv4Addresses()));
        }
        return snapshot;
    }

    private String describeActiveInterfaces() {
        StringBuilder result = new StringBuilder();
        for (NetworkInterfaceDescriptor descriptor : transport.activeInterfaces()) {
            if (result.length() > 0) {
                result.append(", ");
            }
            result.append(descriptor.displayName()).append(" (").append(descriptor.primaryIpv4().orElse("?")).append(')');
        }
        return result.toString();
    }

    private void maybeLogDebugSummary(int payloadBytes, PlaceholderContext context) {
        if (!activeConfig.debug()) {
            return;
        }
        long now = nanoClock.getAsLong();
        if (hasLoggedDebug && (now - lastDebugLogNanos) < debugLogThrottleNanos) {
            return;
        }
        hasLoggedDebug = true;
        lastDebugLogNanos = now;

        logger.info("[DEBUG] LAN multicast: "
                + transport.activeInterfaces().size() + " interface(s), "
                + payloadBytes + " bytes, "
                + context.onlinePlayers() + "/" + context.maxPlayers() + " players, "
                + packetsSent + " sent, "
                + packetsFailed + " failed, group="
                + activeConfig.multicastAddress() + ":" + activeConfig.multicastPort()
                + ", TTL=" + activeConfig.ttl());
    }

    private void logRateLimitedFailure(String message, Throwable cause) {
        long now = nanoClock.getAsLong();
        if (hasLoggedFailure && (now - lastFailureLogNanos) < failureLogThrottleNanos) {
            return;
        }
        hasLoggedFailure = true;
        lastFailureLogNanos = now;
        logger.warn(message, cause);
    }

    private int resolveAdvertisedPort(BroadcastConfig config) throws IOException {
        if (!config.isAutoPort()) {
            return config.serverPort();
        }
        int detected = serverStatusProvider.detectedServerPort();
        if (detected < LanDiscoveryProtocol.MIN_PORT || detected > LanDiscoveryProtocol.MAX_PORT) {
            throw new IOException("ServerStatusProvider returned an invalid listening port: " + detected);
        }
        return detected;
    }

    private static boolean isNetworkConfigChanged(BroadcastConfig left, BroadcastConfig right) {
        return !left.multicastAddress().equals(right.multicastAddress())
                || left.multicastPort() != right.multicastPort()
                || left.ttl() != right.ttl()
                || !left.networkInterface().equalsIgnoreCase(right.networkInterface())
                || !left.networkInterfaceExcludes().equals(right.networkInterfaceExcludes());
    }

    private void scheduleStartRetry(BroadcastConfig config) {
        cancelStartRetry();
        startRetryTask = scheduler.scheduleAtFixedRate(
                () -> retryStart(config),
                START_RETRY_INTERVAL,
                START_RETRY_INTERVAL
        );
    }

    private void retryStart(BroadcastConfig config) {
        if (stateMachine.current() != BroadcasterState.FAILED) {
            cancelStartRetry();
            return;
        }
        try {
            startInternal(config);
            logger.info("Network is ready. LAN broadcast started using: " + describeActiveInterfaces());
        } catch (IOException | RuntimeException exception) {
            // Already announced once; status() keeps exposing the latest error.
            if (config.debug()) {
                logger.info("[DEBUG] LAN broadcast start retry failed: " + describe(exception));
            }
        }
    }

    private void cancelStartRetry() {
        if (startRetryTask != null) {
            startRetryTask.cancel();
            startRetryTask = null;
        }
    }

    private static String describe(Throwable throwable) {
        return throwable.getMessage() != null ? throwable.getMessage() : throwable.getClass().getSimpleName();
    }

    private void schedulePeriodicTask(long intervalMs) {
        cancelPeriodicTask();
        periodicTask = scheduler.scheduleAtFixedRate(
                this::broadcastTick,
                Duration.ZERO,
                Duration.ofMillis(intervalMs)
        );
    }

    private void cancelPeriodicTask() {
        if (periodicTask != null) {
            periodicTask.cancel();
            periodicTask = null;
        }
    }

    private void closeTransportSafely() {
        try {
            transport.close();
        } catch (IOException exception) {
            logger.warn("Failed to close multicast transport during state cleanup.", exception);
        }
    }

    private void invalidatePayloadCache() {
        cachedOnline = Integer.MIN_VALUE;
        cachedMax = Integer.MIN_VALUE;
        cachedPort = Integer.MIN_VALUE;
        cachedMotdTemplate = null;
        cachedPayload = null;
    }

    private void publishStatus() {
        statusRef.set(new BroadcasterStatus(
                stateMachine.current(),
                advertisedPort,
                transport.activeInterfaces(),
                cycles,
                packetsSent,
                packetsFailed,
                lastSuccessEpochMillis,
                lastError
        ));
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws IOException;
    }
}
