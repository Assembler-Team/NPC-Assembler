package net.to0pa.npc_assembler.impl.block;

import net.minecraft.nbt.CompoundTag;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

// A block whose type is not registered (addon missing). Keeps its saved data and does nothing when run.
@ApiStatus.Internal
public final class Unknown extends Program {
    private final BlockKind kind;
    private final CompoundTag data;

    public Unknown(String id, String type, CompoundTag data) {
        super(id);
        this.kind = BlockKind.unknown(type);
        this.data = data.copy();
        this.data.remove("type");
        this.data.remove("id");
    }

    public String type() {
        return kind.key();
    }

    @Override
    public BlockKind kind() {
        return kind;
    }

    @Override
    protected void write(ValueOutput output) {
        for (String key : NbtAccess.keys(data)) {
            output.store(key, ItemData.RAW_TAG_CODEC, data.get(key));
        }
    }

    @Override
    public Unknown copy() {
        return new Unknown(id, kind.key(), data);
    }
}
