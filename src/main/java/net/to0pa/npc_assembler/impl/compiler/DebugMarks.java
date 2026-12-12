package net.to0pa.npc_assembler.impl.compiler;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The debug section of a module: from which instruction on the code belongs to which block. A block is named by its
 * place in the script: its index, then for every output gone into, the output and the index in it.
 */
@ApiStatus.Internal
public final class DebugMarks {
    public static final String SECTION = "debug";

    record Mark(int pc, List<Integer> block) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("pc").forGetter(Mark::pc),
                Codec.INT.listOf().fieldOf("block").forGetter(Mark::block)
        ).apply(instance, Mark::new));
    }

    private static final Codec<List<Mark>> CODEC = Mark.CODEC.listOf().fieldOf("marks").codec();

    private DebugMarks() {}

    static CompoundTag save(List<Mark> marks) {
        return (CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, marks).result().orElseThrow();
    }

    /**
     * The block the instruction at {@code pc} came from.
     */
    public static Optional<List<Integer>> blockAt(CompoundTag section, int pc) {
        List<Mark> marks = CODEC.parse(NbtOps.INSTANCE, section).result().orElseGet(ArrayList::new);
        Optional<List<Integer>> block = Optional.empty();
        for (Mark mark : marks) {
            if (mark.pc() <= pc) {
                block = mark.block().isEmpty() ? Optional.empty() : Optional.of(mark.block());
            }
        }
        return block;
    }
}
