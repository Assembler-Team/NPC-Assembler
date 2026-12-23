package net.to0pa.npc_assembler.impl.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.host.HostApi;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

// /npc_assembler: single root command for dialogs, narrators, bytecode dumps, and host-api export.
@ApiStatus.Internal
public final class NpcAssemblerCommand {
    // longer listings are only written to the file
    private static final int MAX_CHAT_LINES = 40;
    public static final String ROOT_LITERAL = NpcAssembler.MOD_ID;
    public static final String NARRATOR_LITERAL = "narrator";

    private NpcAssemblerCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(ROOT_LITERAL)
                //~ if >=1.21.11 'source -> source.hasPermission(2)' -> 'Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)'
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("dialog")
                        .then(Commands.literal("start")
                                .then(Commands.argument("npc", EntityArgument.entity())
                                        .executes(ctx -> startDialog(ctx, List.of(ctx.getSource().getPlayerOrException())))
                                        .then(Commands.argument("players", EntityArgument.players())
                                                .executes(ctx -> startDialog(ctx, EntityArgument.getPlayers(ctx, "players"))))))
                        .then(Commands.literal("end")
                                .executes(ctx -> endDialog(List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(ctx -> endDialog(EntityArgument.getPlayers(ctx, "players"))))))
                .then(Commands.literal(NARRATOR_LITERAL)
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Narrators.ids(ctx.getSource().getServer()), builder))
                                .executes(ctx -> narrate(ctx, List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(ctx -> narrate(ctx, EntityArgument.getPlayers(ctx, "players"))))))
                .then(Commands.literal("dump")
                        .then(Commands.argument("npc", EntityArgument.entity()).executes(NpcAssemblerCommand::dump)))
                .then(Commands.literal("host-api").executes(NpcAssemblerCommand::hostApi)));
    }

    private static int startDialog(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players)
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

    private static int endDialog(Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            DialogManager.end(player);
        }
        return players.size();
    }

    // /npc_assembler narrator <id> [players]: starts a narrator's dialog for the players (the one running it by default)
    private static int narrate(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        String id = StringArgumentType.getString(ctx, "id");
        Optional<CompiledNpc> narrator = Narrators.get(ctx.getSource().getServer(), id);
        if (narrator.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("npc_assembler.command.no_narrator", id));
            return 0;
        }
        int started = 0;
        for (ServerPlayer player : players) {
            DialogManager.startNarrator(player, id, narrator.get());
            started++;
        }
        return started;
    }

    private static int dump(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(ctx, "npc");
        Optional<CompiledNpc> npc = NpcHolder.get(entity);
        if (npc.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("npc_assembler.command.not_npc"));
            return 0;
        }
        String listing;
        try {
            listing = npc.get().disassemble();
        } catch (RuntimeException e) {
            ctx.getSource().sendFailure(Component.translatable("npc_assembler.command.dump_failed", String.valueOf(e.getMessage())));
            return 0;
        }
        Optional<Path> file = write("dumps/" + entity.getStringUUID() + ".npcasm", listing);
        if (file.isEmpty()) {
            return fileFailed(ctx);
        }
        List<String> lines = listing.lines().toList();
        lines.stream().limit(MAX_CHAT_LINES)
                .forEach(line -> ctx.getSource().sendSuccess(() -> Component.literal(line), false));
        int omitted = lines.size() - MAX_CHAT_LINES;
        if (omitted > 0) {
            ctx.getSource().sendSuccess(() -> Component.translatable("npc_assembler.command.dump_more", omitted), false);
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("npc_assembler.command.written", file.get().toString()), false);
        return 1;
    }

    private static int hostApi(CommandContext<CommandSourceStack> ctx) {
        Optional<Path> file = write("host-api.json", HostApi.json(MinecraftHost.registry()));
        if (file.isEmpty()) {
            return fileFailed(ctx);
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("npc_assembler.command.written", file.get().toString()), false);
        return 1;
    }

    private static int fileFailed(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendFailure(Component.translatable("npc_assembler.command.write_failed"));
        return 0;
    }

    private static Optional<Path> write(String name, String text) {
        Path file = Platform.INSTANCE.configDir().resolve(NpcAssembler.MOD_ID).resolve(name);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
            return Optional.of(file);
        } catch (IOException e) {
            NpcAssembler.LOGGER.warn("Could not write {}", file, e);
            return Optional.empty();
        }
    }
}
