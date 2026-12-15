package net.to0pa.npc_assembler.impl.util;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

// Turns ValueOutput/ValueInput read/write methods into codecs that work with any DynamicOps.
@ApiStatus.Internal
public final class ValueCodecs {
    private ValueCodecs() {}

    public static <T> Codec<T> bridged(BiConsumer<T, ValueOutput> writer, Function<ValueInput, T> reader) {
        return Codec.of(new Encoder<>() {
            @Override
            public <O> DataResult<O> encode(T value, DynamicOps<O> ops, O prefix) {
                OpsValueOutput<O> output = OpsValueOutput.create(ops);
                writer.accept(value, output);
                return DataResult.success(output.build());
            }
        }, new Decoder<>() {
            @Override
            public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input) {
                Optional<OpsValueInput<O>> view = OpsValueInput.create(ops, input);
                return view.map(oOpsValueInput -> DataResult.success(Pair.of(reader.apply(oOpsValueInput), input))).orElseGet(() -> DataResult.error(() -> "Not a compound"));
            }
        }, "ValueCodec");
    }

}
