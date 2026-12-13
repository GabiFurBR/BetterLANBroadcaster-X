package com.betterlanbroadcasterx.paper.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.admin.AdminOperationResult;
import com.betterlanbroadcasterx.core.admin.BlbxAdminService;
import com.betterlanbroadcasterx.core.admin.DefaultBlbxAdminService;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.ControlPanelOpener;
import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigStore;
import com.betterlanbroadcasterx.core.i18n.YamlTranslationService;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterLifecycle;
import com.betterlanbroadcasterx.core.lifecycle.BroadcasterState;
import com.betterlanbroadcasterx.core.menu.ControlPanelController;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceSelector;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.ScheduledTaskHandle;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaperCommandExecutorTest {

    private YamlTranslationService translations;
    private BlbxAdminService adminService;
    private ControlPanelOpener panelOpener;
    private PaperCommandExecutor executor;
    private Command bukkitCommand;
    private AtomicBoolean panelOpened;

    @BeforeEach
    void setUp() {
        translations = new YamlTranslationService(null, false, BlbxLogger.noop());
        translations.reload();

        BroadcasterLifecycle lifecycle = new BroadcasterLifecycle() {
            private volatile BroadcasterState state = BroadcasterState.STOPPED;

            @Override
            public CompletableFuture<Void> start(BroadcastConfig config) {
                state = BroadcasterState.RUNNING;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> stop() {
                state = BroadcasterState.STOPPED;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> reconfigure(BroadcastConfig newConfig) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<Void> shutdown() {
                state = BroadcasterState.STOPPED;
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public BroadcasterState state() {
                return state;
            }

            @Override
            public BroadcasterStatus status() {
                return new BroadcasterStatus(state, 25565, List.of(), 0L, 0L, 0L, 0L, null);
            }
        };

        ConfigStore inMemoryStore = new ConfigStore() {
            private volatile BroadcastConfig stored = BroadcastConfig.defaults();

            @Override
            public BroadcastConfig load() {
                return stored;
            }

            @Override
            public BroadcastConfig reload() {
                return stored;
            }

            @Override
            public void save(BroadcastConfig config) {
                stored = config;
            }

            @Override
            public CompletableFuture<Void> saveAsync(BroadcastConfig config) {
                stored = config;
                return CompletableFuture.completedFuture(null);
            }
        };

        adminService = new DefaultBlbxAdminService(
                lifecycle,
                inMemoryStore,
                () -> List.of(
                        new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false)
                ),
                new NetworkInterfaceSelector(),
                translations,
                BlbxLogger.noop(),
                Runnable::run,
                BroadcastConfig.defaults().toBuilder().language("pt-BR").build(),
                "0.1.0-SNAPSHOT"
        );

        panelOpened = new AtomicBoolean(false);
        panelOpener = (sender, session, view) -> panelOpened.set(true);

        ControlPanelController controller = new ControlPanelController(adminService, translations);
        BlbxCommandRouter router = new BlbxCommandRouter(adminService, translations, controller, panelOpener);
        executor = new PaperCommandExecutor(router, new ImmediatePaperScheduler(), BlbxLogger.noop());
        bukkitCommand = mock(Command.class);
    }

    @Test
    void noArgumentsAndAliasesDisplayHelp() {
        for (String alias : List.of("blb", "blbx", "betterlanbroadcaster")) {
            Player player = mockPlayer("Admin", true);
            boolean handled = executor.onCommand(player, bukkitCommand, alias, new String[0]);
            assertTrue(handled);

            List<String> messages = capturedMessages(player);
            assertFalse(messages.isEmpty());
            assertTrue(messages.stream().anyMatch(m -> m.contains("/" + alias + " help")
                    || m.contains("BetterLANBroadcasterX")));
        }
    }

    @Test
    void deniesExecutionWithoutAdminPermission() {
        Player player = mockPlayer("Guest", false);
        executor.onCommand(player, bukkitCommand, "blb", new String[]{"status"});

        List<String> messages = capturedMessages(player);
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains(translations.translate("command.permission_denied")));
    }

    @Test
    void consoleCannotOpenGuiMenu() {
        ConsoleCommandSender console = mock(ConsoleCommandSender.class);
        when(console.getName()).thenReturn("CONSOLE");
        when(console.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);

        executor.onCommand(console, bukkitCommand, "blb", new String[]{"menu"});

        assertFalse(panelOpened.get());
        List<String> messages = capturedConsoleMessages(console);
        assertFalse(messages.isEmpty());
        assertTrue(messages.get(0).contains(translations.translate("command.menu.unsupported", java.util.Map.of("label", "blb"))));
    }

    @Test
    void authorizedPlayerOpensGuiMenu() {
        Player player = mockPlayer("Admin", true);
        executor.onCommand(player, bukkitCommand, "blbx", new String[]{"menu"});
        assertTrue(panelOpened.get());
    }

    @Test
    void tabCompletionSuggestsSubcommandsForAuthorizedSenderAndEmptyForUnauthorized() {
        Player authorized = mockPlayer("Admin", true);
        List<String> suggestions = executor.onTabComplete(authorized, bukkitCommand, "blb", new String[]{"st"});
        assertTrue(suggestions.contains("start"));
        assertTrue(suggestions.contains("stop"));
        assertTrue(suggestions.contains("status"));

        Player unauthorized = mockPlayer("Guest", false);
        List<String> deniedSuggestions = executor.onTabComplete(unauthorized, bukkitCommand, "blb", new String[]{""});
        assertTrue(deniedSuggestions.isEmpty());
    }

    @Test
    void invalidSubcommandDisplaysUnknownAndHelp() {
        Player player = mockPlayer("Admin", true);
        executor.onCommand(player, bukkitCommand, "blb", new String[]{"nonexistent"});

        List<String> messages = capturedMessages(player);
        assertFalse(messages.isEmpty());
        assertTrue(messages.stream().anyMatch(m -> m.contains("nonexistent") && m.contains("/blb help")));
    }

    @Test
    void administrativeFailureReportsLocalizedError() {
        BlbxAdminService failingAdmin = mock(BlbxAdminService.class);
        when(failingAdmin.startBroadcasting()).thenReturn(CompletableFuture.completedFuture(
                AdminOperationResult.failure("command.start.failed", "Simulated bind failure")
        ));
        when(failingAdmin.activeLocale()).thenReturn(com.betterlanbroadcasterx.core.i18n.SupportedLocale.PT_BR);
        when(failingAdmin.currentConfig()).thenReturn(BroadcastConfig.defaults());

        ControlPanelController controller = new ControlPanelController(failingAdmin, translations);
        BlbxCommandRouter router = new BlbxCommandRouter(failingAdmin, translations, controller, panelOpener);
        PaperCommandExecutor failingExecutor = new PaperCommandExecutor(router, new ImmediatePaperScheduler(), BlbxLogger.noop());

        Player player = mockPlayer("Admin", true);
        failingExecutor.onCommand(player, bukkitCommand, "blb", new String[]{"start"});

        List<String> messages = capturedMessages(player);
        assertFalse(messages.isEmpty());
        assertTrue(messages.stream().anyMatch(m -> m.contains("Simulated bind failure")));
    }

    private static Player mockPlayer(String name, boolean admin) {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(admin);
        return player;
    }

    private static List<String> capturedMessages(Player player) {
        ArgumentCaptor<Component> captor = ArgumentCaptor.forClass(Component.class);
        verify(player, atLeastOnce()).sendMessage(captor.capture());
        return captor.getAllValues().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .toList();
    }

    private static List<String> capturedConsoleMessages(ConsoleCommandSender console) {
        ArgumentCaptor<Component> captor = ArgumentCaptor.forClass(Component.class);
        verify(console, atLeastOnce()).sendMessage(captor.capture());
        return captor.getAllValues().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .toList();
    }

    private static final class ImmediatePaperScheduler implements PaperPlatformScheduler {
        @Override
        public boolean isFoliaExperimental() {
            return false;
        }

        @Override
        public void runGlobal(Runnable task) {
            task.run();
        }

        @Override
        public void runForPlayer(Player player, Runnable task) {
            task.run();
        }

        @Override
        public void runAsync(Runnable task) {
            task.run();
        }

        @Override
        public ScheduledTaskHandle scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            return new ScheduledTaskHandle() {
                @Override
                public void cancel() {
                }

                @Override
                public boolean isCancelled() {
                    return false;
                }
            };
        }

        @Override
        public void close() {
        }
    }
}
