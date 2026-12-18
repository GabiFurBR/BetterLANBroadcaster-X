package com.betterlanbroadcasterx.bukkit.platform;

import com.betterlanbroadcasterx.bukkit.compat.paper.PaperCompatFactory;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderApiMotdTest {

    private static final PlaceholderContext CONTEXT = new PlaceholderContext(3, 20);

    private final Queue<Runnable> serverThread = new ArrayDeque<>();
    private final AtomicLong clock = new AtomicLong();
    private final AtomicInteger calls = new AtomicInteger();

    @Test
    void resolvesOnlyOnTheServerThreadAndRefreshesWhenOld() {
        PlaceholderApiMotd motd = motd(text -> text.replace("%n%", "" + calls.incrementAndGet()));

        assertNull(motd.resolve("%n%"));
        assertNull(motd.resolve("%n%"));
        assertEquals(0, calls.get());
        assertEquals(1, serverThread.size());

        serverThread.remove().run();
        assertEquals("1", motd.resolve("%n%"));
        assertTrue(serverThread.isEmpty());

        clock.addAndGet(PlaceholderApiMotd.REFRESH_INTERVAL.toNanos());
        assertEquals("1", motd.resolve("%n%"));
        serverThread.remove().run();
        assertEquals("2", motd.resolve("%n%"));
    }

    @Test
    void neverAnnouncesTheOldMotdAfterItChanges() {
        PlaceholderApiMotd motd = motd(text -> text.replace("%n%", "x"));
        motd.resolve("old %n%");
        serverThread.remove().run();

        assertNull(motd.resolve("new %n%"));
        serverThread.remove().run();
        assertEquals("new x", motd.resolve("new %n%"));
    }

    @Test
    void announcesTheTemplateWhenPlaceholderApiFails() {
        PlaceholderApiMotd motd = motd(text -> {
            throw new NoClassDefFoundError("me/clip");
        });
        motd.resolve("&aHi %n%");
        serverThread.remove().run();
        assertEquals("&aHi %n%", motd.resolve("&aHi %n%"));
    }

    @Test
    void placeholderColorsWorkTogetherWithMiniMessageAndCorePlaceholders() {
        PlaceholderApiMotd motd = motd(text -> text.replace("%rank%", "\u00A7x\u00A7f\u00A7f\u00A70\u00A70\u00A70\u00A7cVIP"));
        BukkitMotdPlaceholderResolver resolver = new BukkitMotdPlaceholderResolver(
                new CorePlaceholderResolver("26.2", "Paper"), motd, PaperCompatFactory.createMiniMessageBridge(), BlbxLogger.noop());
        String template = "<green>{server} {version}</green> %rank% {online}";

        assertNull(resolver.resolve(template, CONTEXT));
        serverThread.remove().run();
        String resolved = resolver.resolve(template, CONTEXT);
        assertTrue(resolved.startsWith("\u00A7aPaper 26.2"), resolved);
        assertTrue(resolved.endsWith("\u00A7cVIP 3"), resolved);
        assertFalse(resolved.contains("<") || resolved.contains("&"), resolved);
    }

    @Test
    void ignoresPlaceholderApiWhenTheMotdHasNoPlaceholder() {
        BukkitMotdPlaceholderResolver resolver = new BukkitMotdPlaceholderResolver(
                new CorePlaceholderResolver(), motd(text -> "wrong"), null, BlbxLogger.noop());

        assertFalse(resolver.isDynamic("100% vanilla {online}"));
        assertEquals("100% vanilla 3", resolver.resolve("100% vanilla {online}", CONTEXT));
        assertTrue(serverThread.isEmpty());
    }

    private PlaceholderApiMotd motd(UnaryOperator<String> placeholderApi) {
        return new PlaceholderApiMotd(placeholderApi, serverThread::add, clock::get, BlbxLogger.noop());
    }
}
