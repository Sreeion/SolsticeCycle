package org.sreeion.solsticecycle.command;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.sreeion.solsticecycle.Config;
import org.sreeion.solsticecycle.Main;

/**
 * {@code /solsticecycle reload} re-reads the world serverconfig file from disk,
 * applies the values and pushes them to every online player immediately.
 * {@code /solsticecycle sync} just re-sends the current values.
 */
public final class ConfigCommand {
    private ConfigCommand() {
    }

    public static void register(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("solsticecycle")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reload")
                        .executes(ConfigCommand::reload))
                .then(Commands.literal("sync")
                        .executes(ConfigCommand::sync)));
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        var path = server.getWorldPath(LevelResource.ROOT)
                .resolve("serverconfig")
                .resolve("solsticecycle-server.toml");
        if (!Config.reloadFromFile(path)) {
            source.sendFailure(Component.translatable(
                    "solsticecycle.command.reloadFailed", path.toString()));
            return 0;
        }
        broadcast(server);
        source.sendSuccess(() -> Component.translatable("solsticecycle.command.reloaded"), true);
        return 1;
    }

    private static int sync(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        broadcast(source.getServer());
        source.sendSuccess(() -> Component.translatable("solsticecycle.command.synced"), true);
        return 1;
    }

    private static void broadcast(MinecraftServer server) {
        var payload = Config.syncPayload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
