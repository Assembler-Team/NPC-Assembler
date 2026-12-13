package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// Value block "True / False".
@ApiStatus.Internal
public final class BooleanValue extends ValueBlock<Boolean> {
    public boolean value;

    public BooleanValue(String id, boolean value) {
        super(id);
        this.value = value;
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @Override
    public Boolean preview() {
        return value;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.BOOLEAN_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putBoolean("value", value);
    }

    static BooleanValue read(String id, ValueInput input) {
        return new BooleanValue(id, input.getBooleanOr("value", true));
    }

    @Override
    public BooleanValue copy() {
        return new BooleanValue(id, value);
    }

    public static BooleanValue createDefault() {
        return new BooleanValue(null, true);
    }
}
