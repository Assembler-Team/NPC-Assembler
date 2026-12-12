package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.Locale;

// Value block "Calculation": [number] op [number] (see TwoNumberValue).
@ApiStatus.Internal
public final class CalculationValue extends TwoNumberValue<Double> {
    public enum Operator implements StringRepresentable {
        ADD("+"), SUBTRACT("-"), MULTIPLY("×"), DIVIDE("÷"), REMAINDER("%"), POWER("^");

        public static final Codec<Operator> CODEC = StringRepresentable.fromEnum(Operator::values);

        public final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        double apply(double a, double b) {
            return switch (this) {
                case ADD -> a + b;
                case SUBTRACT -> a - b;
                case MULTIPLY -> a * b;
                // nothing sensible to give for a division by 0
                case DIVIDE -> b == 0 ? 0 : a / b;
                case REMAINDER -> b == 0 ? 0 : a % b;
                case POWER -> Math.pow(a, b);
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.operator." + getSerializedName();
        }
    }

    public Operator operator;

    public CalculationValue(String id, Operator operator) {
        super(id);
        this.operator = operator;
    }

    @Override
    public String symbol() {
        return operator.symbol;
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public Double preview() {
        double a = previewOf(FIRST, 0.0);
        double b = previewOf(SECOND, 0.0);
        return NumberValue.clamp(operator.apply(a, b));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.CALCULATION_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("operator", Operator.CODEC, operator);
    }

    static CalculationValue read(String id, ValueInput input) {
        return new CalculationValue(id, input.read("operator", Operator.CODEC).orElse(Operator.ADD));
    }

    @Override
    public CalculationValue copy() {
        return copyExternals(new CalculationValue(id, operator));
    }

    // 1 + 1, with a Number block in each hole
    public static CalculationValue createDefault() {
        return new CalculationValue(null, Operator.ADD).withNumbers();
    }
}
