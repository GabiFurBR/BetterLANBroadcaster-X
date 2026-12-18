package com.betterlanbroadcasterx.core.placeholder;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CorePlaceholderResolverTest {

    private final CorePlaceholderResolver resolver = new CorePlaceholderResolver();

    @Test
    @DisplayName("Replaces {online} and {max} placeholders deterministically in a single pass")
    void resolvesCorePlaceholders() {
        PlaceholderContext context = new PlaceholderContext(12, 100);

        assertEquals("Survival [12/100] (12 online)", resolver.resolve("Survival [{online}/{max}] ({online} online)", context));
        assertEquals("", resolver.resolve("", context));
        assertEquals("", resolver.resolve(null, context));
        assertEquals("Literal {unknown} braces", resolver.resolve("Literal {unknown} braces", context));
    }

    @Test
    @DisplayName("Replaces {version} and {server}, or leaves them when the platform does not know them")
    void resolvesVersionAndServer() {
        PlaceholderContext context = new PlaceholderContext(1, 2);

        assertEquals("Paper 1.21.11 (1/2)", new CorePlaceholderResolver("1.21.11", "Paper")
                .resolve("{server} {version} ({online}/{max})", context));
        assertEquals("{server} {version}", new CorePlaceholderResolver(null, " ").resolve("{server} {version}", context));
        assertEquals("{version}", new CorePlaceholderResolver("26.2", "{version}").resolve("{server}", context));
    }

    @Test
    @DisplayName("Validates non-negative player counts in PlaceholderContext")
    void validatesPlaceholderContextBounds() {
        assertThrows(IllegalArgumentException.class, () -> new PlaceholderContext(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> new PlaceholderContext(0, -5));
    }

    @Test
    @DisplayName("Verifies approved project identity constants and noop logger")
    void verifiesIdentityConstantsAndNoopLogger() {
        assertEquals("BetterLANBroadcasterX", BlbxIdentity.NAME);
        assertEquals("BLBX", BlbxIdentity.ABBREVIATION);
        assertEquals("One broadcaster. Every platform.", BlbxIdentity.SLOGAN);
        assertEquals("blb", BlbxIdentity.PRIMARY_COMMAND);
        assertEquals(List.of("blbx", "betterlanbroadcaster"), BlbxIdentity.COMMAND_ALIASES);
        assertEquals("betterlanbroadcasterx.admin", BlbxIdentity.ADMIN_PERMISSION);

        BlbxLogger logger = BlbxLogger.noop();
        assertDoesNotThrow(() -> {
            logger.info("info");
            logger.warn("warn");
            logger.warn("warn", new RuntimeException("test"));
            logger.error("error");
            logger.error("error", new RuntimeException("test"));
            logger.debug("debug");
        });
    }
}
