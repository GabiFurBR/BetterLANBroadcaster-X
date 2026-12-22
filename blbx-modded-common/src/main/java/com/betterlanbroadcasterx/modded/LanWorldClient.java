package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.network.JvmNetworkInterfaceProvider;
import com.betterlanbroadcasterx.core.network.NioDatagramMulticastTransport;
import com.betterlanbroadcasterx.core.placeholder.CorePlaceholderResolver;
import com.betterlanbroadcasterx.core.placeholder.PlaceholderResolver;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.core.platform.DefaultBlbxScheduler;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import org.slf4j.LoggerFactory;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Entry point of the game itself, used by the loaders and by the mixins.
 *
 * <p>Nothing here may break the game, not even a Minecraft version that changed the code BLBX relies on. That is why
 * {@link LinkageError} is handled too.</p>
 */
public final class LanWorldClient {

    private static final BlbxLogger LOGGER = new ModLogger(LoggerFactory.getLogger("BetterLANBroadcasterX"));

    private static volatile LanWorldClient instance;

    private final PlaceholderResolver placeholders;
    private final LanWorldAnnouncer announcer;

    private LanWorldClient(ModPlatform platform) {
        placeholders = new CorePlaceholderResolver(
                SharedConstants.getCurrentVersion().name(), platform.displayName());
        announcer = new LanWorldAnnouncer(
                platform.configDirectory().resolve(LanWorldAnnouncer.CONFIG_FILE),
                placeholders,
                new DefaultBlbxScheduler("BLBX-" + platform.displayName() + "-Worker"),
                new JvmNetworkInterfaceProvider(LOGGER),
                ipv6Group -> new NioDatagramMulticastTransport(LOGGER, ipv6Group),
                LOGGER
        );
    }

    public static void start(ModPlatform platform) {
        try {
            instance = new LanWorldClient(platform);
        } catch (RuntimeException | LinkageError exception) {
            LOGGER.error("BLBX could not start, so Minecraft announces LAN worlds as always.", exception);
        }
    }

    /**
     * @param pinger Minecraft's announcement of the open world
     * @param port   port of that world
     * @param group  multicast group the game announces to
     * @param open   whether the world is still open to LAN
     * @return {@code false} when Minecraft must send its own packet
     */
    public static boolean takesOver(Object pinger, String port, InetAddress group, BooleanSupplier open) {
        LanWorldClient client = instance;
        return client != null && client.announcer.takesOver(pinger, open, () -> openWorld(
                Integer.parseInt(port),
                group instanceof Inet6Address ipv6Group ? ipv6Group : null
        ));
    }

    public static void stop(Object pinger) {
        LanWorldClient client = instance;
        if (client != null) {
            client.announcer.stop(pinger);
        }
    }

    /**
     * Creates the button that opens the BLBX options.
     *
     * @param menu Minecraft's menu that opens the world to LAN
     * @param add  adds the button to that menu
     */
    public static void addButton(Screen menu, int width, Consumer<Button> add) {
        LanWorldClient client = instance;
        if (client == null) {
            return;
        }
        try {
            add.accept(Button.builder(LanWorldScreen.text("button"), button -> client.openScreen(menu))
                    .width(width)
                    .tooltip(Tooltip.create(LanWorldScreen.text("button.tooltip")))
                    .build());
        } catch (RuntimeException | LinkageError exception) {
            logUnavailableScreen(exception);
        }
    }

    private void openScreen(Screen menu) {
        try {
            LanWorld world = openWorld(0, null);
            LanWorldText text = new LanWorldText(placeholders, world.player(), world.name());
            show(new LanWorldScreen(
                    menu,
                    announcer,
                    template -> text.resolve(template, world.placeholderContext()),
                    LOGGER
            ));
        } catch (RuntimeException | LinkageError exception) {
            logUnavailableScreen(exception);
        }
    }

    static void show(Screen screen) {
        Minecraft minecraft = Minecraft.getInstance();
        try {
            minecraft.setScreen(screen);
        } catch (NoSuchMethodError movedInMinecraft26_2) {
            try {
                minecraft.gui.getClass().getMethod("setScreen", Screen.class).invoke(minecraft.gui, screen);
            } catch (ReflectiveOperationException exception) {
                exception.addSuppressed(movedInMinecraft26_2);
                throw new IllegalStateException("This Minecraft version opens screens in another way.", exception);
            }
        }
    }

    private static LanWorld openWorld(int port, Inet6Address ipv6Group) {
        Minecraft minecraft = Minecraft.getInstance();
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("No world of this player is open.");
        }
        return new LanWorld(
                minecraft.getUser().getName(),
                server.getWorldData().getLevelName(),
                port,
                ipv6Group,
                new ModServerStatusProvider(server)::placeholderContext
        );
    }

    private static void logUnavailableScreen(Throwable cause) {
        LOGGER.error("The BLBX options are unavailable in this Minecraft version. Edit "
                + LanWorldAnnouncer.CONFIG_FILE + " instead.", cause);
    }
}
