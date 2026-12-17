package com.betterlanbroadcasterx.core.update;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.i18n.TranslationService;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.core.ui.BlbxPalette;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Periodically looks for a newer release and tells the console once and administrators when they join.
 *
 * <p>Nothing is downloaded. Failures only appear in debug output, because an offline server is normal on a
 * LAN. Requests run on their own short-lived thread so a slow connection never delays broadcasting.</p>
 */
public final class UpdateNotifier {

    static final Duration FIRST_CHECK_DELAY = Duration.ofSeconds(5);
    static final Duration CHECK_INTERVAL = Duration.ofHours(12);

    private final String currentVersion;
    private final UpdateSource source;
    private final TranslationService translationService;
    private final BlbxScheduler scheduler;
    private final BlbxLogger logger;

    private ScheduledTaskHandle task;
    private volatile PublishedVersion available;

    public UpdateNotifier(
            String currentVersion,
            UpdateSource source,
            TranslationService translationService,
            BlbxScheduler scheduler,
            BlbxLogger logger
    ) {
        this.currentVersion = Objects.requireNonNull(currentVersion, "currentVersion must not be null");
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.translationService = Objects.requireNonNull(translationService, "translationService must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    public synchronized void setEnabled(boolean enabled) {
        if (enabled == (task != null)) {
            return;
        }
        if (enabled) {
            task = scheduler.scheduleAtFixedRate(this::checkInBackground, FIRST_CHECK_DELAY, CHECK_INTERVAL);
        } else {
            task.cancel();
            task = null;
            available = null;
        }
    }

    /**
     * Returns the {@code §}-formatted notice for {@code viewer}, or empty when there is no update or the
     * viewer is not an administrator.
     */
    public Optional<String> noticeFor(PermissionSubject viewer) {
        PublishedVersion update = available;
        if (update == null || !viewer.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return Optional.empty();
        }
        return Optional.of(BlbxPalette.brandBadge() + BlbxPalette.TEXT_PRIMARY.legacyCode() + describe(update));
    }

    private void checkInBackground() {
        Thread thread = new Thread(this::check, "BLBX-Update-Check");
        thread.setDaemon(true);
        thread.start();
    }

    void check() {
        PublishedVersion newest = null;
        try {
            for (PublishedVersion candidate : source.fetch()) {
                if (VersionNumber.isNewer(candidate.number(), newest != null ? newest.number() : currentVersion)) {
                    newest = candidate;
                }
            }
        } catch (IOException | RuntimeException exception) {
            logger.debug("Update check failed: " + exception);
            return;
        }

        synchronized (this) {
            if (task == null || newest == null || newest.equals(available)) {
                return;
            }
            available = newest;
        }
        logger.info(describe(newest));
    }

    private String describe(PublishedVersion update) {
        return translationService.translate(
                "update.available",
                Map.of("latest", update.number(), "current", currentVersion, "url", update.url())
        );
    }
}
