package net.to0pa.npc_assembler.impl.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collection;
import java.util.List;

@ApiStatus.Internal
public final class DialogCommand {
    private DialogCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        NpcCommand.register(dispatcher);
        dispatcher.register(Commands.literal("dialog")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("start")
                        .then(Commands.argument("npc", EntityArgument.entity())
                                .executes(ctx -> start(ctx, List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(ctx -> start(ctx, EntityArgument.getPlayers(ctx, "players"))))))
                .then(Commands.literal("end")
                        .executes(ctx -> end(List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(ctx -> end(EntityArgument.getPlayers(ctx, "players"))))));
    }

    private static int start(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players)
            throws CommandSyntaxException {
        Entity npc = EntityArgument.getEntity(ctx, "npc");
        int started = 0;
        for (ServerPlayer player : players) {
            if (DialogManager.startWith(player, npc)) {
                started++;
            }
        }
        if (started == 0) {
            ctx.getSource().sendFailure(Component.translatable("npc_assembler.command.not_npc"));
        }
        return started;
    }

    private static int end(Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            DialogManager.end(player);
        }
        return players.size();
    }
}
