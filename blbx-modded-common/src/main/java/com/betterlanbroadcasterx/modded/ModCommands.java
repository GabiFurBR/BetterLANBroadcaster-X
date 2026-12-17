package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.BlbxIdentity;
import com.betterlanbroadcasterx.core.command.BlbxCommandRouter;
import com.betterlanbroadcasterx.core.command.SubcommandDefinition;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.function.Supplier;

/**
 * Registers {@code /blb} and its aliases and forwards them to the running {@link ModRuntime}.
 *
 * <p>The commands declare no requirement on purpose: Minecraft asks players to confirm every click on a
 * restricted command, which would make the chat menu unusable. {@link ModRuntime} checks the permission.</p>
 */
final class ModCommands {

    private static final String ARGUMENTS = "arguments";

    private ModCommands() {
    }

    /**
     * @param runtime returns the active runtime, or {@code null} while the server is starting or stopping
     */
    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Supplier<ModRuntime> runtime) {
        register(dispatcher, BlbxIdentity.PRIMARY_COMMAND, runtime);
        for (String alias : BlbxIdentity.COMMAND_ALIASES) {
            register(dispatcher, alias, runtime);
        }
    }

    /**
     * Uses only literals and one text argument, because Minecraft 26.4 rejects custom suggestion providers.
     */
    private static void register(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String label,
            Supplier<ModRuntime> runtime
    ) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label)
                .executes(context -> execute(runtime.get(), context.getSource(), label, ""));
        for (SubcommandDefinition definition : BlbxCommandRouter.SUBCOMMANDS) {
            String subcommand = definition.name();
            LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(subcommand)
                    .executes(context -> execute(runtime.get(), context.getSource(), label, subcommand));
            // The buttons of the chat menu run "/blb menu <action>", which is not part of the documented usage.
            if (definition.acceptsArguments() || subcommand.equals("menu")) {
                node.then(Commands.argument(ARGUMENTS, greedyString()).executes(context -> execute(
                        runtime.get(),
                        context.getSource(),
                        label,
                        subcommand + " " + context.getArgument(ARGUMENTS, String.class)
                )));
            }
            root.then(node);
        }
        dispatcher.register(root);
    }

    /**
     * Minecraft 26.4 replaced Brigadier's string arguments with its own and rejects the old ones. The new
     * class does not exist in the older versions this mod also supports, so it is looked up at runtime.
     */
    @SuppressWarnings("unchecked")
    private static ArgumentType<String> greedyString() {
        try {
            return (ArgumentType<String>) Class.forName("net.minecraft.commands.arguments.StringArgument")
                    .getMethod("greedyString")
                    .invoke(null);
        } catch (ClassNotFoundException olderMinecraft) {
            return StringArgumentType.greedyString();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("This Minecraft version changed its command arguments.", exception);
        }
    }

    private static int execute(ModRuntime runtime, CommandSourceStack source, String label, String input) {
        ModCommandSender sender = new ModCommandSender(source);
        if (runtime == null) {
            sender.sendMessage("[BLBX] BetterLANBroadcasterX is not active.");
            return 0;
        }
        runtime.execute(sender, label, split(input.trim()));
        return Command.SINGLE_SUCCESS;
    }

    static String[] split(String input) {
        return input.isEmpty() ? new String[0] : input.split(" +");
    }
}
