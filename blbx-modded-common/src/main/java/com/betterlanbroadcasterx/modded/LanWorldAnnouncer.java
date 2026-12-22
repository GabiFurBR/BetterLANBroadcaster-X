package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.YamlConfigStore;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.protocol.LanPacketCodec;
import com.betterlanbroadcasterx.core.runtime.LanBroadcastEngine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Inet6Address;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Announces the world that this player opened to LAN, in place of Minecraft.
 *
 * <p>Minecraft's own announcement thread keeps running and asks {@link #takesOver} before each packet. Whenever BLBX
 * cannot announce, the game does it as always, so a world never disappears from the list because of BLBX.</p>
 */
final class LanWorldAnnouncer {

    static final String CONFIG_FILE = "lan-world.yml";
    static final BroadcastConfig DEFAULTS = BroadcastConfig.builder().motd(LanWorldText.DEFAULT).build();

    private static final String DEFAULT_CONFIG_RESOURCE = "/lan-world-default-config.yml";

    private final YamlConfigStore configStore;
    private final PlaceholderResolver placeholders;
    private final BlbxScheduler scheduler;
    private final NetworkInterfaceProvider interfaceProvider;
    private final Function<Inet6Address, MulticastTransport> transports;
    private final BlbxLogger logger;

    // Guarded by this.
    private Session session;

    /**
     * @param transports creates the transport that also announces to the given IPv6 group, which may be {@code null}
     */
    LanWorldAnnouncer(
            Path configFile,
            PlaceholderResolver placeholders,
            BlbxScheduler scheduler,
            NetworkInterfaceProvider interfaceProvider,
            Function<Inet6Address, MulticastTransport> transports,
            BlbxLogger logger
    ) {
        this.configStore = new YamlConfigStore(configFile, scheduler::runAsync, DEFAULT_CONFIG_RESOURCE, DEFAULTS);
        this.placeholders = Objects.requireNonNull(placeholders, "placeholders must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.interfaceProvider = Objects.requireNonNull(interfaceProvider, "interfaceProvider must not be null");
        this.transports = Objects.requireNonNull(transports, "transports must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    /**
     * Starts announcing on the first call for a world.
     *
     * @param pinger Minecraft's announcement of the world
     * @param open   whether that world is still open to LAN
     * @return {@code false} when Minecraft must send its own packet
     */
    synchronized boolean takesOver(Object pinger, BooleanSupplier open, Supplier<LanWorld> world) {
        if (session == null) {
            // Without this check, a world closed at this very moment would be announced forever.
            if (!open.getAsBoolean()) {
                return true;
            }
            session = new Session(pinger);
            session.start(world);
        }
        return session.pinger == pinger && session.isAnnouncing();
    }

    synchronized void stop(Object pinger) {
        if (session != null && session.pinger == pinger) {
            session.stop();
            session = null;
        }
    }

    CompletableFuture<Options> readOptions() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                BroadcastConfig config = configStore.load();
                return new Options(config, interfaceProvider.listInterfaces().stream()
                        .filter(NetworkInterfaceDescriptor::isMulticastEligible)
                        .toList());
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }, scheduler::runAsync);
    }

    /**
     * Saves the options and applies them to the open world, if there is one.
     */
    CompletableFuture<Void> save(BroadcastConfig config) {
        return configStore.saveAsync(config).thenRun(() -> apply(config));
    }

    private synchronized void apply(BroadcastConfig config) {
        if (session != null) {
            session.apply(config);
        }
    }

    /**
     * @param adapters network adapters that can announce right now
     */
    record Options(BroadcastConfig config, List<NetworkInterfaceDescriptor> adapters) {
    }

    /**
     * One world, from the moment it is opened to LAN until it is closed.
     */
    private final class Session {

        private final Object pinger;
        // Both stay null while BLBX cannot announce this world.
        private LanBroadcastEngine engine;
        private BroadcastConfig config;

        private Session(Object pinger) {
            this.pinger = pinger;
        }

        private void start(Supplier<LanWorld> world) {
            try {
                engine = createEngine(world.get());
                apply(configStore.load());
            } catch (IOException | RuntimeException | LinkageError exception) {
                logger.error("BLBX cannot announce this LAN world, so Minecraft announces it.", exception);
            }
        }

        private void apply(BroadcastConfig newConfig) {
            if (engine == null) {
                return;
            }
            config = newConfig;
            engine.stop();
            if (config.broadcastEnabled()) {
                logger.info("Announcing this world on the LAN.");
                engine.startWithRetry(config);
            } else {
                logger.info("This world is not announced on the LAN, because broadcast-enabled is false.");
            }
        }

        private boolean isAnnouncing() {
            if (config == null) {
                return false;
            }
            // A chosen adapter is waited for. With the automatic choice, the game may still find a way.
            return !config.broadcastEnabled()
                    || !config.isAutoInterface()
                    || engine.state() != BroadcasterState.FAILED;
        }

        private void stop() {
            if (engine == null) {
                return;
            }
            engine.shutdown().whenComplete((ignored, error) -> {
                if (error != null) {
                    logger.warn("Error closing the LAN announcement.", error);
                }
            });
        }

        private LanBroadcastEngine createEngine(LanWorld world) {
            return new LanBroadcastEngine(
                    new LanPacketCodec(),
                    interfaceProvider,
                    new NetworkInterfaceSelector(),
                    transports.apply(world.ipv6Group()),
                    world,
                    new LanWorldText(placeholders, world.player(), world.name()),
                    scheduler,
                    false,
                    logger,
                    System::nanoTime,
                    System::currentTimeMillis,
                    LanBroadcastEngine.DEFAULT_RECOVERY_THROTTLE_NANOS,
                    LanBroadcastEngine.DEFAULT_FAILURE_LOG_THROTTLE_NANOS,
                    LanBroadcastEngine.DEFAULT_DEBUG_LOG_THROTTLE_NANOS
            );
        }
    }
}
