package net.to0pa.npc_assembler.impl.npc;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import org.jetbrains.annotations.ApiStatus;

/**
 * Reads NPCs saved before programs were compiled (their blocks, without a module) and compiles them.
 * <p>
 * To be removed for 1.0.0: delete this class and make {@link CompiledNpc#CODEC} the current format alone.
 */
@ApiStatus.Internal
final class LegacyProgramImport {
    private LegacyProgramImport() {}

    static Codec<CompiledNpc> orImport(Codec<CompiledNpc> current) {
        return Codec.of(current, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<CompiledNpc, T>> decode(DynamicOps<T> ops, T input) {
                // a current NPC that fails to load must not be taken for an old one: that would drop its module
                if (ops.get(input, "module").result().isPresent()) {
                    return current.decode(ops, input);
                }
                return NpcProgram.CODEC.decode(ops, input).map(decoded -> decoded.mapFirst(LegacyProgramImport::compile));
            }
        }, "CompiledNpc");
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
