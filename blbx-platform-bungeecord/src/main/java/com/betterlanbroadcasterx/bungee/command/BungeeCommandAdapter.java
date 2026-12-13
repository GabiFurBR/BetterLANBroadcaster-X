package com.betterlanbroadcasterx.bungee.command;

import com.betterlanbroadcasterx.bungee.panel.BungeeChatControlPanel;
import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * BungeeCord/Waterfall {@link Command} and {@link TabExecutor} registering {@code /blb} with
 * aliases {@code /blbx} and {@code /betterlanbroadcaster}, delegating all business logic to
 * {@link BlbxCommandRouter} and routing chat Control Panel actions to {@link BungeeChatControlPanel}.
 */
public final class BungeeCommandAdapter extends Command implements TabExecutor {

    private final BlbxCommandRouter router;
    private final BungeeChatControlPanel chatControlPanel;
    private final BlbxLogger logger;

    public BungeeCommandAdapter(
            BlbxCommandRouter router,
            BungeeChatControlPanel chatControlPanel,
            BlbxLogger logger
    ) {
        super(
                BlbxIdentity.PRIMARY_COMMAND,
                null,
                BlbxIdentity.COMMAND_ALIASES.toArray(String[]::new)
        );
        this.router = Objects.requireNonNull(router, "router must not be null");
        this.chatControlPanel = Objects.requireNonNull(chatControlPanel, "chatControlPanel must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String[] safeArgs = args == null ? new String[0] : args;
        if (safeArgs.length >= 2 && "menu".equalsIgnoreCase(safeArgs[0])) {
            chatControlPanel.handleMenuCommand(
                    sender,
                    BlbxIdentity.PRIMARY_COMMAND,
                    Arrays.copyOfRange(safeArgs, 1, safeArgs.length)
            );
            return;
        }

        BungeeCommandSender adapted = new BungeeCommandSender(sender);
        CommandContext context = CommandContext.of(adapted, BlbxIdentity.PRIMARY_COMMAND, safeArgs);
        router.execute(context).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /blb for " + adapted.name() + ".", error);
            }
        });
    }

    @Override
    public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }
        String[] safeArgs = args == null ? new String[0] : args;
        if (safeArgs.length >= 2 && "menu".equalsIgnoreCase(safeArgs[0]) && sender instanceof ProxiedPlayer player) {
            return chatControlPanel.suggestMenuArguments(player, Arrays.copyOfRange(safeArgs, 1, safeArgs.length));
        }

        BungeeCommandSender adapted = new BungeeCommandSender(sender);
        CommandContext context = CommandContext.of(adapted, BlbxIdentity.PRIMARY_COMMAND, safeArgs);
        return router.suggest(context);
    }
}
