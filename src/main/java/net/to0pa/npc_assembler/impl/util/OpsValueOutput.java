package net.to0pa.npc_assembler.impl.util;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;

// A ValueOutput writing directly into any DynamicOps, so JSON gets real booleans instead of NBT's 1.
// Children resolve lazily. Call #build() only once writing is done.
@ApiStatus.Internal
public final class OpsValueOutput<T> implements ValueOutput {
    private final DynamicOps<T> ops;
    private final List<Pair<T, Supplier<T>>> entries = new ArrayList<>();

    private OpsValueOutput(DynamicOps<T> ops) {
        this.ops = ops;
    }

    public static <T> OpsValueOutput<T> create(DynamicOps<T> ops) {
        return new OpsValueOutput<>(ops);
    }

    public T build() {
        return ops.createMap(entries.stream().map(pair -> Pair.of(pair.getFirst(), pair.getSecond().get())));
    }

    private void put(String name, T value) {
        entries.add(Pair.of(ops.createString(name), () -> value));
    }

    static <V> Optional<V> successOrPartial(DataResult<V> result) {
        Optional<V> success = result.result();
        if (success.isPresent()) {
            return success;
        }
        result.error().ifPresent(error -> NpcAssembler.LOGGER.warn("Could not encode NPC assembler data: {}", error.message()));
        return partialOf(result);
    }

    //? if >=1.21 {
    private static <V> Optional<V> partialOf(DataResult<V> result) {
        return result.error().flatMap(DataResult.Error::partialValue);
    }
    //?} else {
    /*private static <V> Optional<V> partialOf(DataResult<V> result) {
        return result.resultOrPartial(message -> {});
    }
    *///?}

    @Override
    public <V> void store(String name, Codec<V> codec, V value) {
        successOrPartial(codec.encodeStart(ops, value)).ifPresent(encoded -> put(name, encoded));
    }

    @Override
    public <V> void storeNullable(String name, Codec<V> codec, @Nullable V value) {
        if (value != null) {
            store(name, codec, value);
        }
    }

    @Override
    @Deprecated
    @SuppressWarnings("deprecation")
    public <V> void store(MapCodec<V> codec, V value) {
        // merge the encoded object's fields into this one
        successOrPartial(codec.encoder().encodeStart(ops, value))
                .flatMap(encoded -> ops.getMap(encoded).result())
                .ifPresent(map -> map.entries().forEach(pair -> entries.add(Pair.of(pair.getFirst(), pair::getSecond))));
    }

    @Override
    public void putBoolean(String name, boolean value) {
        put(name, ops.createBoolean(value));
    }

    @Override
    public void putByte(String name, byte value) {
        put(name, ops.createByte(value));
    }

    @Override
    public void putShort(String name, short value) {
        put(name, ops.createNumeric(value));
    }

    @Override
    public void putInt(String name, int value) {
        put(name, ops.createInt(value));
    }

    @Override
    public void putLong(String name, long value) {
        put(name, ops.createNumeric(value));
    }

    @Override
    public void putFloat(String name, float value) {
        put(name, ops.createNumeric(value));
    }

    @Override
    public void putDouble(String name, double value) {
        put(name, ops.createNumeric(value));
    }

    @Override
    public void putString(String name, String value) {
        put(name, ops.createString(value));
    }

    @Override
    public void putIntArray(String name, int[] value) {
        put(name, ops.createIntList(IntStream.of(value)));
    }

    @Override
    public ValueOutput child(String name) {
        OpsValueOutput<T> child = new OpsValueOutput<>(ops);
        entries.add(Pair.of(ops.createString(name), child::build));
        return child;
    }

    @Override
    public ValueOutputList childrenList(String name) {
        List<Supplier<T>> children = new ArrayList<>();
        entries.add(Pair.of(ops.createString(name), () -> ops.createList(children.stream().map(Supplier::get))));
        return new ValueOutputList() {
            @Override
            public ValueOutput addChild() {
                OpsValueOutput<T> child = new OpsValueOutput<>(ops);
                children.add(child::build);
                return child;
            }

            @Override
            public void discardLast() {
                if (!children.isEmpty()) {
                    children.remove(children.size() - 1);
                }
            }

            @Override
            public boolean isEmpty() {
                return children.isEmpty();
            }
        };
    }

    @Override
    public <V> TypedOutputList<V> list(String name, Codec<V> codec) {
        List<T> values = new ArrayList<>();
        entries.add(Pair.of(ops.createString(name), () -> ops.createList(values.stream())));
        return new TypedOutputList<>() {
            @Override
            public void add(V value) {
                successOrPartial(codec.encodeStart(ops, value)).ifPresent(values::add);
            }

            @Override
            public boolean isEmpty() {
                return values.isEmpty();
            }
        };
    }

    @Override
    public void discard(String name) {
        entries.removeIf(pair -> ops.getStringValue(pair.getFirst()).result().map(name::equals).orElse(false));
    }

    @Override
    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
