package com.betterlanbroadcasterx.bukkit;

import com.betterlanbroadcasterx.bukkit.command.BukkitCommandExecutor;
import com.betterlanbroadcasterx.bukkit.command.BukkitCommandSender;
import com.betterlanbroadcasterx.bukkit.gui.BlbxBukkitInventoryHolder;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitGuiSessionManager;
import com.betterlanbroadcasterx.bukkit.gui.BukkitMenuRenderer;
import com.betterlanbroadcasterx.bukkit.platform.BukkitMotdPlaceholderResolver;
import com.betterlanbroadcasterx.bukkit.platform.BukkitServerStatusProvider;
import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuSection;
import com.betterlanbroadcasterx.core.menu.MenuView;
import com.betterlanbroadcasterx.core.network.MulticastTransport;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BukkitAdapterTest {

    @TempDir
    Path tempDir;

    @Test
    void startupRegistersCommandsListenersGeneratesPtBrConfigAndShutsDownIdempotently() throws Exception {
        Server server = mockBukkitServer();
        Plugin plugin = mockEnabledPlugin();
        PluginCommand cmd = mock(PluginCommand.class);
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(cmd);
        MulticastTransport transport = mock(MulticastTransport.class);

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "0.1.0-SNAPSHOT",
                BlbxLogger.noop(),
                () -> false,
                () -> List.of(new NetworkInterfaceDescriptor("eth0", "Ethernet", List.of("192.168.1.10"), true, false, true, false, false)),
                transport,
                Clock.systemUTC(),
                null
        );

        runtime.startup();
        assertTrue(runtime.isOperational());
        assertEquals(SupportedLocale.PT_BR, runtime.adminService().activeLocale());
        assertTrue(Files.isRegularFile(tempDir.resolve("config.yml")));
        assertTrue(Files.readString(tempDir.resolve("config.yml"), StandardCharsets.UTF_8).contains("language: pt-BR"));
        assertTrue(Files.isRegularFile(tempDir.resolve("lang").resolve("pt-BR.yml")));
        verify(cmd).setExecutor(any(CommandExecutor.class));
        verify(cmd).setTabCompleter(any(TabCompleter.class));
        verify(server.getPluginManager(), times(2)).registerEvents(any(Listener.class), eq(plugin));

        runtime.shutdown();
        runtime.shutdown();
        assertFalse(runtime.isOperational());
        verify(transport, times(1)).close();
    }

    @Test
    void refusesToStartOnFoliaAndRollsBackOnMalformedYamlOrMissingCommand() throws Exception {
        Server server = mockBukkitServer();
        Plugin plugin = mockEnabledPlugin();
        MulticastTransport transport = mock(MulticastTransport.class);

        // Guard against Folia
        BukkitPluginRuntime foliaBlocked = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "0.1.0-SNAPSHOT",
                BlbxLogger.noop(),
                () -> true,
                List::of,
                transport,
                Clock.systemUTC(),
                null
        );
        assertThrows(IllegalStateException.class, foliaBlocked::startup);
        assertFalse(foliaBlocked.isOperational());
        verify(transport, atLeastOnce()).close();

        // Malformed YAML preserves user file
        Path brokenDir = tempDir.resolve("broken");
        Files.createDirectories(brokenDir);
        String malformed = "broadcast-enabled: [broken";
        Files.writeString(brokenDir.resolve("config.yml"), malformed, StandardCharsets.UTF_8);
        BukkitPluginRuntime brokenRuntime = new BukkitPluginRuntime(
                plugin,
                server,
                brokenDir,
                "0.1.0-SNAPSHOT",
                BlbxLogger.noop(),
                () -> false,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null
        );
        assertThrows(IOException.class, brokenRuntime::startup);
        assertEquals(malformed, Files.readString(brokenDir.resolve("config.yml"), StandardCharsets.UTF_8));
    }

    @Test
    void commandExecutorHandlesAliasesPermissionsConsoleAndTabCompletion() throws Exception {
        Server server = mockBukkitServer();
        when(server.isPrimaryThread()).thenReturn(true);
        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "0.1.0-SNAPSHOT",
                BlbxLogger.noop(),
                () -> false,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null
        );

        try {
            runtime.startup();
            BukkitCommandExecutor executor = new BukkitCommandExecutor(
                    runtime.commandRouter(),
                    runtime.scheduler(),
                    BlbxLogger.noop()
            );
            Command command = mock(Command.class);

            ConsoleCommandSender console = mock(ConsoleCommandSender.class);
            when(console.getName()).thenReturn("CONSOLE");
            when(console.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
            assertTrue(executor.onCommand(console, command, "blbx", new String[0]));
            verify(console, atLeastOnce()).sendMessage(anyString());

            Player unauthorized = mock(Player.class);
            when(unauthorized.getName()).thenReturn("Guest");
            when(unauthorized.isOnline()).thenReturn(true);
            when(unauthorized.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(false);
            executor.onCommand(unauthorized, command, "blb", new String[]{"status"});
            verify(unauthorized, atLeastOnce()).sendMessage(anyString());
            assertTrue(executor.onTabComplete(unauthorized, command, "blb", new String[]{""}).isEmpty());

            Player admin = mock(Player.class);
            when(admin.getName()).thenReturn("Admin");
            when(admin.isOnline()).thenReturn(true);
            when(admin.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);
            List<String> suggestions = executor.onTabComplete(admin, command, "betterlanbroadcaster", new String[]{"st"});
            assertTrue(suggestions.contains("start"));
            assertTrue(suggestions.contains("stop"));
            assertTrue(suggestions.contains("status"));
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void bukkitGuiProtectsInventoryAndDispatchesAsyncChatToMainThread() throws Exception {
        Server server = mockBukkitServer();
        List<Runnable> queuedMainThreadTasks = new ArrayList<>();
        BukkitScheduler bukkitScheduler = mock(BukkitScheduler.class);
        when(server.getScheduler()).thenReturn(bukkitScheduler);
        when(server.isPrimaryThread()).thenReturn(false);
        when(bukkitScheduler.runTask(any(Plugin.class), any(Runnable.class))).thenAnswer(inv -> {
            queuedMainThreadTasks.add(inv.getArgument(1));
            return mock(BukkitTask.class);
        });
        when(server.createInventory(any(InventoryHolder.class), anyInt(), anyString())).thenAnswer(inv -> {
            Inventory inventory = mock(Inventory.class);
            when(inventory.getHolder()).thenReturn(inv.getArgument(0));
            when(inventory.getSize()).thenReturn(inv.getArgument(1));
            return inventory;
        });

        Plugin plugin = mockEnabledPlugin();
        when(server.getPluginCommand(BlbxIdentity.PRIMARY_COMMAND)).thenReturn(mock(PluginCommand.class));

        BukkitPluginRuntime runtime = new BukkitPluginRuntime(
                plugin,
                server,
                tempDir,
                "0.1.0-SNAPSHOT",
                BlbxLogger.noop(),
                () -> false,
                List::of,
                mock(MulticastTransport.class),
                Clock.systemUTC(),
                null
        );

        try {
            runtime.startup();
            BukkitGuiSessionManager sessions = new BukkitGuiSessionManager();
            BukkitMenuRenderer renderer = new BukkitMenuRenderer(server, (m, t, l, h, p) -> mock(ItemStack.class));
            var controller = new com.betterlanbroadcasterx.core.menu.ControlPanelController(
                    runtime.adminService(),
                    new com.betterlanbroadcasterx.core.i18n.YamlTranslationService(null, false, BlbxLogger.noop())
            );
            BukkitGuiManager gui = new BukkitGuiManager(
                    controller,
                    renderer,
                    sessions,
                    runtime.scheduler(),
                    new com.betterlanbroadcasterx.core.i18n.YamlTranslationService(null, false, BlbxLogger.noop()),
                    BlbxLogger.noop()
            );

            Player player = mock(Player.class);
            UUID uuid = UUID.randomUUID();
            when(player.getUniqueId()).thenReturn(uuid);
            when(player.getName()).thenReturn("SpigotAdmin");
            when(player.isOnline()).thenReturn(true);
            when(player.hasPermission(BlbxIdentity.ADMIN_PERMISSION)).thenReturn(true);

            ControlPanelSession coreSession = new ControlPanelSession("SpigotAdmin");
            MenuView view = controller.open(player::hasPermission, coreSession).join().updatedView();
            gui.open(new BukkitCommandSender(player, runtime.scheduler()), coreSession, view);
            queuedMainThreadTasks.remove(0).run();
            assertEquals(1, sessions.activeCount());

            // Inventory manipulation is cancelled while ordinary inventories are left untouched
            BlbxBukkitInventoryHolder holder = new BlbxBukkitInventoryHolder(
                    uuid,
                    sessions.getSession(uuid).orElseThrow().sessionToken(),
                    MenuSection.MAIN_DASHBOARD
            );
            Inventory blbxTop = mock(Inventory.class);
            when(blbxTop.getHolder()).thenReturn(holder);
            when(blbxTop.getSize()).thenReturn(54);
            InventoryView invView = mock(InventoryView.class);
            when(invView.getTopInventory()).thenReturn(blbxTop);

            InventoryClickEvent shiftClick = mock(InventoryClickEvent.class);
            when(shiftClick.getView()).thenReturn(invView);
            when(shiftClick.getWhoClicked()).thenReturn(player);
            when(shiftClick.getClickedInventory()).thenReturn(blbxTop);
            when(shiftClick.getClick()).thenReturn(ClickType.SHIFT_LEFT);
            gui.onInventoryClick(shiftClick);
            verify(shiftClick).setCancelled(true);

            // AsyncPlayerChatEvent must NOT call player.hasPermission() off-thread
            var active = sessions.getSession(uuid).orElseThrow();
            coreSession.navigateTo(MenuSection.MOTD_SETTINGS);
            coreSession.expectTextInput("motd");
            sessions.markAwaitingTextInput(active);
            org.mockito.Mockito.clearInvocations(player);

            AsyncPlayerChatEvent chatEvent = mock(AsyncPlayerChatEvent.class);
            when(chatEvent.getPlayer()).thenReturn(player);
            when(chatEvent.getMessage()).thenReturn("Spigot LAN Server");
            gui.onAsyncPlayerChat(chatEvent);

            verify(chatEvent).setCancelled(true);
            verify(player, never()).hasPermission(anyString());
            assertEquals(1, queuedMainThreadTasks.size());

            // Execute on main thread -> permission verified and MOTD staged
            queuedMainThreadTasks.remove(0).run();
            verify(player, atLeastOnce()).hasPermission(BlbxIdentity.ADMIN_PERMISSION);
            assertTrue(coreSession.pendingEdit().isPresent());
            assertEquals("Spigot LAN Server", coreSession.pendingEdit().get().proposedDisplayValue());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    void bukkitSchedulerHandlesConcurrentShutdownWithoutLeaksAndStatusTracksPlayers() throws Exception {
        Server server = mockBukkitServer();
        BukkitScheduler bukkitScheduler = mock(BukkitScheduler.class);
        when(server.getScheduler()).thenReturn(bukkitScheduler);
        when(server.isPrimaryThread()).thenReturn(false);
        Plugin plugin = mockEnabledPlugin();

        BukkitPlatformScheduler scheduler = new BukkitPlatformScheduler(plugin, server, BlbxLogger.noop());

        // Immediate completion before runTask returns
        BukkitTask immediateTask = mock(BukkitTask.class);
        when(bukkitScheduler.runTask(eq(plugin), any(Runnable.class))).thenAnswer(inv -> {
            Runnable r = inv.getArgument(1);
            CountDownLatch done = new CountDownLatch(1);
            new Thread(() -> {
                r.run();
                done.countDown();
            }).start();
            assertTrue(done.await(3, TimeUnit.SECONDS));
            return immediateTask;
        });
        scheduler.runMainThread(() -> {
        });
        verify(immediateTask, never()).cancel();

        // Racing close() cancels newly created BukkitTask idempotently
        BukkitTask racingTask = mock(BukkitTask.class);
        when(bukkitScheduler.runTask(eq(plugin), any(Runnable.class))).thenAnswer(inv -> {
            scheduler.close();
            return racingTask;
        });
        scheduler.runMainThread(() -> {
        });
        verify(racingTask, times(1)).cancel();
        scheduler.close();
        verify(racingTask, times(1)).cancel();

        // Status provider & MOTD resolver
        BukkitServerStatusProvider status = new BukkitServerStatusProvider(2, 50, 25566);
        status.onPlayerJoin(mock(PlayerJoinEvent.class));
        assertEquals(3, status.placeholderContext().onlinePlayers());
        status.onPlayerQuit(mock(PlayerQuitEvent.class));
        assertEquals(2, status.placeholderContext().onlinePlayers());
        assertEquals(25566, status.detectedServerPort());

        BukkitMotdPlaceholderResolver resolver = new BukkitMotdPlaceholderResolver();
        assertEquals("§aSpigot §7(2/50)", resolver.resolve("&aSpigot &7({online}/{max})", new PlaceholderContext(2, 50)));
    }

    private static Server mockBukkitServer() {
        Server server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
        when(server.getScheduler()).thenReturn(mock(BukkitScheduler.class));
        when(server.getOnlinePlayers()).thenReturn(Collections.emptyList());
        when(server.getMaxPlayers()).thenReturn(50);
        when(server.getPort()).thenReturn(25565);
        when(server.getName()).thenReturn("CraftBukkit");
        when(server.getVersion()).thenReturn("git-Spigot-1.20.4");
        return server;
    }

    private static Plugin mockEnabledPlugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);
        return plugin;
    }
}
