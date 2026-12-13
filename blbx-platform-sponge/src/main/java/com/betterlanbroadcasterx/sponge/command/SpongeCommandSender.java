package com.betterlanbroadcasterx.sponge.command;

import com.betterlanbroadcasterx.core.command.CommandSender;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.spongepowered.api.command.CommandCause;
import org.spongepowered.api.entity.living.player.server.ServerPlayer;

import java.util.Objects;
import java.util.Optional;

/**
 * Adapts a SpongeAPI 10 {@link CommandCause} to the core {@link CommandSender} contract.
 */
public final class SpongeCommandSender implements CommandSender {

    private final CommandCause cause;

    public SpongeCommandSender(CommandCause cause) {
        this.cause = Objects.requireNonNull(cause, "cause must not be null");
    }

    public CommandCause cause() {
        return cause;
    }

    public Optional<ServerPlayer> player() {
        return cause.first(ServerPlayer.class);
    }

    @Override
    public String name() {
        return player().map(ServerPlayer::name).orElse("CONSOLE");
    }

    @Override
    public boolean isPlayer() {
        return player().isPresent();
    }

    @Override
    public boolean supportsGraphicalMenu() {
        return player().isPresent();
    }

    @Override
    public boolean hasPermission(String permission) {
        return cause.hasPermission(permission);
    }

    @Override
    public void sendMessage(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        cause.audience().sendMessage(LegacyComponentSerializer.legacySection().deserialize(message));
    }
}
