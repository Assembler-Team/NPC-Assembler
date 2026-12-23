package net.to0pa.npc_assembler.impl.host.game;

import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import net.to0pa.npc_assembler.impl.block.EditData;
import net.to0pa.npc_assembler.impl.block.ScoreboardModify;
import net.to0pa.npc_assembler.impl.block.Scoreboards;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostArgs;
import com.macuguita.npcasm.host.HostRegistry;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.Type;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

import static net.to0pa.npc_assembler.impl.host.game.Functions.ENTITY;
import static net.to0pa.npc_assembler.impl.host.game.Functions.function;
import static net.to0pa.npc_assembler.impl.host.game.Functions.named;

/**
 * Entity data and scoreboards. An entity can be nil (testing without an NPC): then nothing is read or changed.
 * The variables of paths and values (${player}, ${self}) are filled in by the functions.
 */
@ApiStatus.Internal
public final class DataFunctions {
    private DataFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        data(registry);
        scores(registry);
    }

    private static void data(HostRegistry<MinecraftHostContext> registry) {
        registry.register(function("data.test", Effect.READ)
                .description("Checks the entity's data at a path.")
                .param("entity", ENTITY).param("path", Type.STR).param("check", Type.STR).param("value", Type.STR)
                .returns(Type.BOOL)
                .impl((context, args) -> {
                    Optional<Entity> entity = Functions.entity(args.raw(0));
                    DataCondition.Check check = named(DataCondition.Check.values(), args.string(2));
                    return HostResult.value(entity.isPresent() && DataCondition.test(entity.get(), context.blockContext(),
                            args.string(1), check, args.string(3)));
                }));
        registry.register(function("data.number", Effect.READ)
                .description("The number in the entity's data at a path.")
                .param("entity", ENTITY).param("path", Type.STR).returns(Type.NUM.orNil())
                .impl((context, args) -> first(context.blockContext(), args)
                        .filter(tag -> tag instanceof NumericTag)
                        .map(tag -> HostResult.value(NbtAccess.toDouble((NumericTag) tag)))
                        .orElseGet(HostResult::nil)));
        registry.register(function("data.text", Effect.READ)
                .description("The entity's data at a path, as text.")
                .param("entity", ENTITY).param("path", Type.STR).returns(Type.STR.orNil())
                .impl((context, args) -> {
                    Optional<Tag> tag = first(context.blockContext(), args);
                    if (tag.isEmpty()) {
                        return HostResult.nil();
                    }
                    // a whole compound can be far longer than any text a program may hold
                    String text = NbtAccess.toText(tag.get());
                    int limit = NpcConfig.get().vm.maxTextLength;
                    return HostResult.value(text.length() > limit ? text.substring(0, limit) : text);
                }));
        registry.register(function("data.merge", Effect.WRITE)
                .description("Merges data into the entity's.")
                .param("entity", ENTITY).param("data", Type.STR)
                .impl((context, args) -> {
                    Functions.entity(args.raw(0)).ifPresent(entity ->
                            EditData.merge(context.blockContext(), entity, args.string(1)));
                    return HostResult.nil();
                }));
        registry.register(function("data.modify", Effect.WRITE)
                .description("Changes the entity's data at a path.")
                .param("entity", ENTITY).param("path", Type.STR).param("operation", Type.STR)
                .param("value", Type.STR).param("index", Type.INT)
                .impl((context, args) -> {
                    Functions.entity(args.raw(0)).ifPresent(entity -> EditData.modify(context.blockContext(), entity,
                            args.string(1), named(EditData.Operation.values(), args.string(2)), args.string(3),
                            (int) args.integer(4)));
                    return HostResult.nil();
                }));
    }

    private static Optional<Tag> first(BlockContext context, HostArgs args) {
        return Functions.entity(args.raw(0))
                .flatMap(entity -> DataCondition.find(entity, context, args.string(1)))
                .map(found -> found.get(0));
    }

    private static void scores(HostRegistry<MinecraftHostContext> registry) {
        registry.register(function("score.get", Effect.READ)
                .description("The entity's score, nil when it has none.")
                .param("entity", ENTITY).param("objective", Type.STR).returns(Type.NUM.orNil())
                .impl((context, args) -> Functions.entity(args.raw(0))
                        .map(entity -> Scoreboards.get(context.blockContext().server(), entity,
                                args.string(1).trim()))
                        .map(score -> HostResult.value(score.doubleValue()))
                        .orElseGet(HostResult::nil)));
        registry.register(function("score.change", Effect.WRITE)
                .description("Changes the entity's score.")
                .param("entity", ENTITY).param("objective", Type.STR).param("operation", Type.STR)
                .param("amount", Type.NUM)
                .impl((context, args) -> {
                    Functions.entity(args.raw(0)).ifPresent(entity -> ScoreboardModify.change(
                            context.blockContext().server(), entity, args.string(1).trim(),
                            named(ScoreboardModify.Operation.values(), args.string(2)), args.number(3)));
                    return HostResult.nil();
                }));
    }
}
