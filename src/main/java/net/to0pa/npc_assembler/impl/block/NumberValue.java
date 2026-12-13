package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// Value block "Number": any number, whole or decimal (a coordinate, a speed, an amount of uses...).
@ApiStatus.Internal
public final class NumberValue extends ValueBlock<Double> {
    public static final double MAX = 30_000_000;

    public double number;

    public NumberValue(String id, double number) {
        super(id);
        this.number = clamp(number);
    }

    public static double clamp(double number) {
        return Double.isNaN(number) ? 0 : Math.max(-MAX, Math.min(MAX, number));
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public Double preview() {
        return number;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.NUMBER_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putDouble("number", number);
    }

    static NumberValue read(String id, ValueInput input) {
        return new NumberValue(id, input.getDoubleOr("number", 0));
    }

    @Override
    public NumberValue copy() {
        return new NumberValue(id, number);
    }

    public static NumberValue createDefault() {
        return new NumberValue(null, 1);
    }
}
