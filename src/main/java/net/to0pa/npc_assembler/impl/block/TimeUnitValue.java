package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// Value block "Ticks or Seconds": a time unit.
@ApiStatus.Internal
public final class TimeUnitValue extends ValueBlock<Wait.Unit> {
    public Wait.Unit unit;

    public TimeUnitValue(String id, Wait.Unit unit) {
        super(id);
        this.unit = unit;
    }

    @Override
    public ValueType<Wait.Unit> valueType() {
        return Wait.UNIT_VALUE;
    }

    @Override
    public Wait.Unit preview() {
        return unit;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.TIME_UNIT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("unit", Wait.Unit.CODEC, unit);
    }

    static TimeUnitValue read(String id, ValueInput input) {
        return new TimeUnitValue(id, input.read("unit", Wait.Unit.CODEC).orElse(Wait.Unit.SECONDS));
    }

    @Override
    public TimeUnitValue copy() {
        return new TimeUnitValue(id, unit);
    }

    public static TimeUnitValue createDefault() {
        return new TimeUnitValue(null, Wait.Unit.SECONDS);
    }
}
