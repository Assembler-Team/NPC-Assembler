package net.to0pa.npc_assembler.impl.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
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
import java.util.Optional;

// /npc, for people who look into programs: what an NPC's module does, and what a program may call.
@ApiStatus.Internal
public final class NpcCommand {
    // longer listings are only written to the file
    private static final int MAX_CHAT_LINES = 40;

    private NpcCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("npc")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("dump")
                        .then(Commands.argument("npc", EntityArgument.entity()).executes(NpcCommand::dump)))
                .then(Commands.literal("host-api").executes(NpcCommand::hostApi)));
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
        listing.lines().limit(MAX_CHAT_LINES)
                .forEach(line -> ctx.getSource().sendSuccess(() -> Component.literal(line), false));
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
