package com.betterlanbroadcasterx.paper.command;

import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import com.betterlanbroadcasterx.paper.scheduler.PaperPlatformScheduler;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Objects;

/**
 * Thin Bukkit/Paper command adapter forwarding {@code /blb}, {@code /blbx}, and
 * {@code /betterlanbroadcaster} directly to {@link BlbxCommandRouter} with zero duplicated logic.
 */
public final class PaperCommandExecutor implements CommandExecutor, TabCompleter {

    private final BlbxCommandRouter router;
    private final PaperPlatformScheduler scheduler;
    private final BlbxLogger logger;

    public PaperCommandExecutor(
            BlbxCommandRouter router,
            PaperPlatformScheduler scheduler,
            BlbxLogger logger
    ) {
        this.router = Objects.requireNonNull(router, "router must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        PaperCommandSender adaptedSender = new PaperCommandSender(sender, scheduler);
        CommandContext context = CommandContext.of(adaptedSender, label, args);
        router.execute(context).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /" + label + " for " + sender.getName() + ".", error);
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        PaperCommandSender adaptedSender = new PaperCommandSender(sender, scheduler);
        CommandContext context = CommandContext.of(adaptedSender, alias, args);
        return router.suggest(context);
    }
}
