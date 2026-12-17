package com.betterlanbroadcasterx.sponge.command;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.sponge.panel.SpongeChatControlPanel;
import net.kyori.adventure.text.Component;
import org.spongepowered.api.command.Command;
import org.spongepowered.api.command.CommandCause;
import org.spongepowered.api.command.CommandCompletion;
import org.spongepowered.api.command.CommandResult;
import org.spongepowered.api.command.parameter.ArgumentReader;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * SpongeAPI 10 {@link Command.Raw} adapter forwarding {@code /blb}, {@code /blbx}, and
 * {@code /betterlanbroadcaster} directly to {@link BlbxCommandRouter} and routing chat Control
 * Panel actions ({@code /blb menu <action>}) to {@link SpongeChatControlPanel}.
 */
public final class SpongeCommandAdapter implements Command.Raw {

    private final BlbxCommandRouter router;
    private final SpongeChatControlPanel chatControlPanel;
    private final BlbxLogger logger;
    private final Supplier<CommandResult> successResultSupplier;
    private final Function<String, CommandCompletion> completionFactory;

    public SpongeCommandAdapter(
            BlbxCommandRouter router,
            SpongeChatControlPanel chatControlPanel,
            BlbxLogger logger
    ) {
        this(router, chatControlPanel, logger, CommandResult::success, CommandCompletion::of);
    }

    public SpongeCommandAdapter(
            BlbxCommandRouter router,
            SpongeChatControlPanel chatControlPanel,
            BlbxLogger logger,
            Supplier<CommandResult> successResultSupplier,
            Function<String, CommandCompletion> completionFactory
    ) {
        this.router = Objects.requireNonNull(router, "router must not be null");
        this.chatControlPanel = Objects.requireNonNull(chatControlPanel, "chatControlPanel must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
        this.successResultSupplier = Objects.requireNonNull(successResultSupplier, "successResultSupplier must not be null");
        this.completionFactory = Objects.requireNonNull(completionFactory, "completionFactory must not be null");
    }

    @Override
    public CommandResult process(CommandCause cause, ArgumentReader.Mutable arguments) {
        String[] args = splitArguments(arguments.remaining(), false);
        if (args.length >= 2 && "menu".equalsIgnoreCase(args[0])) {
            chatControlPanel.handleMenuCommand(
                    cause,
                    BlbxIdentity.PRIMARY_COMMAND,
                    Arrays.copyOfRange(args, 1, args.length)
            );
            return successResultSupplier.get();
        }

        SpongeCommandSender adapted = new SpongeCommandSender(cause);
        CommandContext context = CommandContext.of(adapted, BlbxIdentity.PRIMARY_COMMAND, args);
        router.execute(context).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /blb on Sponge for " + adapted.name() + ".", error);
            }
        });
        return successResultSupplier.get();
    }

    @Override
    public List<CommandCompletion> complete(CommandCause cause, ArgumentReader.Mutable arguments) {
        if (!cause.hasPermission(BlbxIdentity.ADMIN_PERMISSION)) {
            return List.of();
        }
        String[] args = splitArguments(arguments.remaining(), true);
        List<String> suggestions;
        if (args.length >= 2 && "menu".equalsIgnoreCase(args[0])) {
            Optional<ServerPlayer> playerOpt = cause.first(ServerPlayer.class);
            suggestions = playerOpt
                    .map(player -> chatControlPanel.suggestMenuArguments(player, Arrays.copyOfRange(args, 1, args.length)))
                    .orElse(List.of());
        } else {
            SpongeCommandSender adapted = new SpongeCommandSender(cause);
            CommandContext context = CommandContext.of(adapted, BlbxIdentity.PRIMARY_COMMAND, args);
            suggestions = router.suggest(context);
        }

        List<CommandCompletion> completions = new ArrayList<>(suggestions.size());
        for (String suggestion : suggestions) {
            completions.add(completionFactory.apply(suggestion));
        }
        return List.copyOf(completions);
    }

    @Override
    public boolean canExecute(CommandCause cause) {
        // Return true so unauthorized players receive BLBX's localized permission_denied feedback.
        return true;
    }

    @Override
    public Optional<Component> shortDescription(CommandCause cause) {
        return Optional.of(Component.text("BetterLANBroadcasterX administration command"));
    }

    @Override
    public Optional<Component> extendedDescription(CommandCause cause) {
        return Optional.of(Component.text("Manage LAN multicast discovery, interfaces, MOTD, and languages."));
    }

    @Override
    public Component usage(CommandCause cause) {
        return Component.text("/blb <help|menu|start|stop|status|reload|info|interfaces|doctor|setmotd|setport|setdelay|setinterface|debug>");
    }

    static String[] splitArguments(String raw, boolean preserveTrailingEmpty) {
        if (raw == null || raw.isEmpty()) {
            return preserveTrailingEmpty ? new String[]{""} : new String[0];
        }
        String trimmedStart = raw.stripLeading();
        if (trimmedStart.isEmpty()) {
            return preserveTrailingEmpty ? new String[]{""} : new String[0];
        }
        boolean endsWithSpace = Character.isWhitespace(raw.charAt(raw.length() - 1));
        String[] tokens = trimmedStart.trim().split("\\s+");
        if (preserveTrailingEmpty && endsWithSpace) {
            String[] extended = Arrays.copyOf(tokens, tokens.length + 1);
            extended[tokens.length] = "";
            return extended;
        }
        return tokens;
    }
}
