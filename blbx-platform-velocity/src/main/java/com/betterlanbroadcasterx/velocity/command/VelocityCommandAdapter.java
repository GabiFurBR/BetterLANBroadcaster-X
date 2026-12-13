package com.betterlanbroadcasterx.velocity.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.velocity.panel.VelocityChatControlPanel;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Thin Velocity {@link SimpleCommand} adapter forwarding {@code /blb}, {@code /blbx}, and
 * {@code /betterlanbroadcaster} to {@link BlbxCommandRouter} and routing chat Control Panel
 * interaction arguments ({@code /blb menu <action>}) to {@link VelocityChatControlPanel}.
 */
public final class VelocityCommandAdapter implements SimpleCommand {

    private final BlbxCommandRouter router;
    private final VelocityChatControlPanel chatControlPanel;
    private final BlbxLogger logger;

    public VelocityCommandAdapter(
            BlbxCommandRouter router,
            VelocityChatControlPanel chatControlPanel,
            BlbxLogger logger
    ) {
        this.router = Objects.requireNonNull(router, "router must not be null");
        this.chatControlPanel = Objects.requireNonNull(chatControlPanel, "chatControlPanel must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        String alias = invocation.alias();
        String[] args = invocation.arguments();

        // Route interactive/textual chat Control Panel actions: /blb menu <index|back|confirm|save|cancel|close|motd ...>
        if (args.length >= 2 && "menu".equalsIgnoreCase(args[0])) {
            String[] panelArgs = Arrays.copyOfRange(args, 1, args.length);
            chatControlPanel.handleMenuCommand(source, alias, panelArgs);
            return;
        }

        VelocityCommandSender adapted = new VelocityCommandSender(source);
        CommandContext context = CommandContext.of(adapted, alias, args);
        router.execute(context).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /" + alias + " for " + adapted.name() + ".", error);
            }
        });
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        CommandSource source = invocation.source();
        if (!source.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }

        String[] args = invocation.arguments();
        if (args.length >= 2 && "menu".equalsIgnoreCase(args[0]) && source instanceof Player player) {
            return chatControlPanel.suggestMenuArguments(player, Arrays.copyOfRange(args, 1, args.length));
        }

        VelocityCommandSender adapted = new VelocityCommandSender(source);
        CommandContext context = CommandContext.of(adapted, invocation.alias(), args);
        return router.suggest(context);
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        // Keep true so unauthorized players receive BLBX's localized permission_denied feedback
        // from BlbxCommandRouter/VelocityChatControlPanel while suggest() still filters suggestions.
        return true;
    }
}
