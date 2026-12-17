package com.betterlanbroadcasterx.core.update;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.BlbxScheduler;
import com.betterlanbroadcasterx.core.platform.PermissionSubject;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateNotifierTest {

    private static final PermissionSubject ADMIN = BlbxIdentity.ADMIN_PERMISSION::equals;
    private static final PermissionSubject PLAYER = permission -> false;

    private final List<String> console = new ArrayList<>();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final YamlTranslationService translations = new YamlTranslationService();

    @BeforeEach
    void useEnglish() {
        translations.setActiveLocale(SupportedLocale.EN_US);
    }

    @Test
    @DisplayName("Reports the newest release once to the console and to every administrator")
    void reportsNewestRelease() {
        UpdateNotifier notifier = notifier(() -> List.of(version("2.1.1"), version("2.10.0"), version("2.3.0")));
        notifier.setEnabled(true);

        notifier.check();
        notifier.check();

        assertEquals(
                List.of("BetterLANBroadcasterX 2.10.0 is available (you have 2.2.0). Download: https://example.test/2.10.0"),
                console
        );
        assertTrue(notifier.noticeFor(ADMIN).orElseThrow().endsWith("https://example.test/2.10.0"));
        assertTrue(notifier.noticeFor(PLAYER).isEmpty());
    }

    @Test
    @DisplayName("Stays silent when up to date or offline")
    void staysSilentWithoutUpdate() {
        UpdateNotifier upToDate = notifier(() -> List.of(version("2.2.0"), version("2.1.1")));
        upToDate.setEnabled(true);
        upToDate.check();

        UpdateNotifier offline = notifier(() -> {
            throw new IOException("offline");
        });
        offline.setEnabled(true);
        offline.check();

        assertTrue(console.isEmpty());
        assertTrue(upToDate.noticeFor(ADMIN).isEmpty());
        assertTrue(offline.noticeFor(ADMIN).isEmpty());
    }

    @Test
    @DisplayName("Disabling cancels the schedule, hides the notice, and ignores a check already in progress")
    void disablingStopsNotices() {
        UpdateNotifier notifier = notifier(() -> List.of(version("2.3.0")));
        notifier.setEnabled(true);
        notifier.setEnabled(true);
        assertEquals(1, scheduler.active);
        notifier.check();

        notifier.setEnabled(false);
        assertEquals(0, scheduler.active);
        assertTrue(notifier.noticeFor(ADMIN).isEmpty());

        notifier.check();
        assertTrue(notifier.noticeFor(ADMIN).isEmpty());
        assertEquals(1, console.size());
    }

    private UpdateNotifier notifier(UpdateSource source) {
        return new UpdateNotifier("2.2.0", source, translations, scheduler, new ConsoleLogger());
    }

    private static PublishedVersion version(String number) {
        return new PublishedVersion(number, "https://example.test/" + number);
    }

    private static final class FakeScheduler implements BlbxScheduler {
        private int active;

        @Override
        public void runAsync(Runnable task) {
            task.run();
        }

        @Override
        public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            active++;
            return new ScheduledTaskHandle() {
                private boolean cancelled;

                @Override
                public void cancel() {
                    cancelled = true;
                    active--;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }
            };
        }

        @Override
        public void close() {
        }
    }

    private final class ConsoleLogger implements BlbxLogger {
        @Override
        public void info(String message) {
            console.add(message);
        }

        @Override
        public void warn(String message) {
            console.add(message);
        }

        @Override
        public void warn(String message, Throwable cause) {
            console.add(message);
        }

        @Override
        public void error(String message) {
            console.add(message);
        }

        @Override
        public void error(String message, Throwable cause) {
            console.add(message);
        }

        @Override
        public void debug(String message) {
        }
    }
}
