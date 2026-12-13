package net.to0pa.npc_assembler.impl.npc;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Reads NPCs saved before programs were compiled (their blocks, without a module) and compiles them.
 * Also upgrades removed pre-bytecode blocks (such as {@code data_condition} into {@code if_condition} with
 * a logic {@code data_value}).
 * <p>
 * To be removed for 1.0.0: delete this class and make {@link CompiledNpc#CODEC} the current format alone.
 */
@ApiStatus.Internal
final class LegacyProgramImport {
    private static final String LEGACY_DATA_CONDITION = "data_condition";
    private static final String QUALIFIED_DATA_CONDITION = NpcAssembler.MOD_ID + ":" + LEGACY_DATA_CONDITION;

    private LegacyProgramImport() {}

    static Codec<CompiledNpc> orImport(Codec<CompiledNpc> current) {
        return Codec.of(current, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<CompiledNpc, T>> decode(DynamicOps<T> ops, T input) {
                // a current NPC that fails to load must not be taken for an old one: that would drop its module
                if (ops.get(input, "module").result().isPresent()) {
                    return current.decode(ops, input);
                }
                T upgraded = upgradeBlocks(ops, input);
                return NpcProgram.CODEC.decode(ops, upgraded)
                        .map(decoded -> Pair.of(compile(decoded.getFirst()), input));
            }
        }, "CompiledNpc");
    }

    static <T> T upgradeBlocks(DynamicOps<T> ops, T value) {
        Optional<MapLike<T>> map = ops.getMap(value).result();
        if (map.isPresent()) {
            return upgradeMap(ops, value, map.get());
        }
        Optional<Stream<T>> stream = ops.getStream(value).result();
        if (stream.isPresent()) {
            List<T> original = stream.get().toList();
            List<T> upgraded = new ArrayList<>(original.size());
            boolean changed = false;
            for (T item : original) {
                T next = upgradeBlocks(ops, item);
                changed |= next != item;
                upgraded.add(next);
            }
            return changed ? ops.createList(upgraded.stream()) : value;
        }
        return value;
    }

    private static <T> T upgradeMap(DynamicOps<T> ops, T original, MapLike<T> map) {
        T typeTag = map.get("type");
        Optional<String> type = typeTag != null ? ops.getStringValue(typeTag).result() : Optional.empty();
        if (type.isPresent() && (type.get().equals(LEGACY_DATA_CONDITION) || type.get().equals(QUALIFIED_DATA_CONDITION))) {
            return upgradeDataCondition(ops, map);
        }
        List<Pair<T, T>> entries = map.entries().toList();
        List<Pair<T, T>> upgraded = new ArrayList<>(entries.size());
        boolean changed = false;
        for (Pair<T, T> entry : entries) {
            T nextValue = upgradeBlocks(ops, entry.getSecond());
            changed |= nextValue != entry.getSecond();
            upgraded.add(Pair.of(entry.getFirst(), nextValue));
        }
        return changed ? ops.createMap(upgraded.stream()) : original;
    }

    private static <T> T upgradeDataCondition(DynamicOps<T> ops, MapLike<T> map) {
        Map<T, T> dataValue = new LinkedHashMap<>();
        dataValue.put(ops.createString("type"), ops.createString("data_value"));
        dataValue.put(ops.createString("returns"), ops.createString("logic"));
        copyIfPresent(ops, map, dataValue, "target");
        copyIfPresent(ops, map, dataValue, "uuid");
        copyIfPresent(ops, map, dataValue, "path");
        copyIfPresent(ops, map, dataValue, "check");
        copyIfPresent(ops, map, dataValue, "value");
        T externalEntity = map.get("external");
        if (externalEntity != null) {
            dataValue.put(ops.createString("external"), upgradeBlocks(ops, externalEntity));
        }

        Map<T, T> conditionSlot = new LinkedHashMap<>();
        conditionSlot.put(ops.createString("value"), ops.createMap(dataValue));
        Map<T, T> ifExternal = new LinkedHashMap<>();
        ifExternal.put(ops.createString("condition_0"), ops.createMap(conditionSlot));

        Map<T, T> ifBlock = new LinkedHashMap<>();
        ifBlock.put(ops.createString("type"), ops.createString("if_condition"));
        copyIfPresent(ops, map, ifBlock, "id");
        ifBlock.put(ops.createString("conditions"), ops.createInt(1));
        ifBlock.put(ops.createString("external"), ops.createMap(ifExternal));
        T ifBranch = map.get("if");
        if (ifBranch != null) {
            ifBlock.put(ops.createString("if_0"), upgradeBlocks(ops, ifBranch));
        }
        T elseBranch = map.get("else");
        if (elseBranch != null) {
            ifBlock.put(ops.createString("else"), upgradeBlocks(ops, elseBranch));
        }
        return ops.createMap(ifBlock);
    }

    private static <T> void copyIfPresent(DynamicOps<T> ops, MapLike<T> source, Map<T, T> target, String key) {
        T value = source.get(key);
        if (value != null) {
            target.put(ops.createString(key), value);
        }
    }

    private static CompiledNpc compile(NpcProgram program) {
        try {
            return CompiledNpc.compile(program);
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.error("Could not compile the old program of {}. Its blocks are kept: open it in the "
                    + "editor, fix it and save", program.info.name, e);
            return CompiledNpc.withoutCode(program);
        }
    }
}
