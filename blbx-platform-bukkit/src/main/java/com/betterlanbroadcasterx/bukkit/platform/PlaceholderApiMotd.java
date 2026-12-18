package com.betterlanbroadcasterx.bukkit.platform;

import com.betterlanbroadcasterx.core.platform.BlbxLogger;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

/**
 * Keeps a copy of the MOTD with its PlaceholderAPI placeholders replaced.
 *
 * <p>Expansions may read any server state, so they only run on the server thread. The broadcast thread
 * reads the last copy and asks for a new one when it gets old.</p>
 */
public final class PlaceholderApiMotd {

    static final Duration REFRESH_INTERVAL = Duration.ofSeconds(5);

    private final UnaryOperator<String> placeholderApi;
    private final Consumer<Runnable> serverThread;
    private final LongSupplier nanoClock;
    private final BlbxLogger logger;
    private final AtomicBoolean refreshing = new AtomicBoolean(false);
    private final AtomicBoolean failureLogged = new AtomicBoolean(false);
    private volatile Copy latest;

    private record Copy(String template, String resolved, long takenAtNanos) {
    }

    /**
     * @param placeholderApi replaces the placeholders of a text; only called through {@code serverThread}
     * @param serverThread   runs a task on the server thread, or the global region on Folia
     */
    public PlaceholderApiMotd(
            UnaryOperator<String> placeholderApi,
            Consumer<Runnable> serverThread,
            LongSupplier nanoClock,
            BlbxLogger logger
    ) {
        this.placeholderApi = Objects.requireNonNull(placeholderApi, "placeholderApi must not be null");
        this.serverThread = Objects.requireNonNull(serverThread, "serverThread must not be null");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    static boolean mayContainPlaceholder(String template) {
        int open = template.indexOf('%');
        return open >= 0 && template.indexOf('%', open + 1) > open;
    }

    /**
     * @return the text with its placeholders replaced, or {@code null} until the server thread has done it once
     */
    String resolve(String template) {
        Copy copy = latest;
        boolean usable = copy != null && copy.template().equals(template);
        if (!usable || nanoClock.getAsLong() - copy.takenAtNanos() >= REFRESH_INTERVAL.toNanos()) {
            requestRefresh(template);
            copy = latest;
            usable = copy != null && copy.template().equals(template);
        }
        return usable ? copy.resolved() : null;
    }

    private void requestRefresh(String template) {
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        try {
            serverThread.accept(() -> {
                try {
                    latest = new Copy(template, replace(template), nanoClock.getAsLong());
                } finally {
                    refreshing.set(false);
                }
            });
        } catch (RuntimeException exception) {
            refreshing.set(false);
            logger.debug("PlaceholderAPI refresh could not be scheduled: " + exception.getMessage());
        }
    }

    private String replace(String template) {
        try {
            String replaced = placeholderApi.apply(template);
            if (replaced != null) {
                return withAmpersandCodes(replaced);
            }
        } catch (RuntimeException | LinkageError exception) {
            if (failureLogged.compareAndSet(false, true)) {
                logger.warn("PlaceholderAPI could not resolve the MOTD. It is announced without its values.", exception);
            }
        }
        return template;
    }

    /**
     * MiniMessage rejects section signs, so colors coming from placeholders go back to {@code &} codes. The
     * RGB marker is dropped because the LAN screen only knows the 16 legacy colors.
     */
    private static String withAmpersandCodes(String text) {
        return text.replace("\u00A7x", "").replace("\u00A7X", "").replace('\u00A7', '&');
    }
}
