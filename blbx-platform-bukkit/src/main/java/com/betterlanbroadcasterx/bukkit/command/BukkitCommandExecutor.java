package com.betterlanbroadcasterx.bukkit.command;

import com.betterlanbroadcasterx.bukkit.scheduler.BukkitPlatformScheduler;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.CommandContext;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Objects;

/**
 * Thin Bukkit/Spigot command adapter delegating {@code /blb}, {@code /blbx}, and
 * {@code /betterlanbroadcaster} directly to {@link BlbxCommandRouter}.
 */
public final class BukkitCommandExecutor implements CommandExecutor, TabCompleter {

    private final BlbxCommandRouter router;
    private final BukkitPlatformScheduler scheduler;
    private final BlbxLogger logger;

    public BukkitCommandExecutor(
            BlbxCommandRouter router,
            BukkitPlatformScheduler scheduler,
            BlbxLogger logger
    ) {
        this.router = Objects.requireNonNull(router, "router must not be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler must not be null");
        this.logger = Objects.requireNonNull(logger, "logger must not be null");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        BukkitCommandSender adapted = new BukkitCommandSender(sender, scheduler);
        CommandContext context = CommandContext.of(adapted, label, args);
        router.execute(context).whenComplete((result, error) -> {
            if (error != null) {
                logger.error("Unexpected failure executing /" + label + " for " + sender.getName() + ".", error);
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        BukkitCommandSender adapted = new BukkitCommandSender(sender, scheduler);
        CommandContext context = CommandContext.of(adapted, alias, args);
        return router.suggest(context);
    }
}
