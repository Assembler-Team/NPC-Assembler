package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.Locale;

// Logic value block "Compare": [number] = [number] (or !=, <, >, <=, >=), true or false (see TwoNumberValue).
@ApiStatus.Internal
public final class CompareValue extends TwoNumberValue<Boolean> {
    // numbers this close count as equal (decimals from calculations are rarely exact)
    private static final double EPSILON = 1.0E-9;

    public enum Comparison implements StringRepresentable {
        EQUAL("="), NOT_EQUAL("!="), LESS("<"), GREATER(">"), LESS_OR_EQUAL("<="), GREATER_OR_EQUAL(">=");

        public static final Codec<Comparison> CODEC = StringRepresentable.fromEnum(Comparison::values);

        public final String symbol;

        Comparison(String symbol) {
            this.symbol = symbol;
        }

        boolean test(double a, double b) {
            boolean equal = Math.abs(a - b) < EPSILON;
            return switch (this) {
                case EQUAL -> equal;
                case NOT_EQUAL -> !equal;
                case LESS -> a < b && !equal;
                case GREATER -> a > b && !equal;
                case LESS_OR_EQUAL -> a < b || equal;
                case GREATER_OR_EQUAL -> a > b || equal;
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.comparison." + getSerializedName();
        }
    }

    public Comparison comparison;

    public CompareValue(String id, Comparison comparison) {
        super(id);
        this.comparison = comparison;
    }

    @Override
    public String symbol() {
        return comparison.symbol;
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @Override
    public Boolean preview() {
        return comparison.test(previewOf(FIRST, 0.0), previewOf(SECOND, 0.0));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.COMPARE_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("comparison", Comparison.CODEC, comparison);
    }

    static CompareValue read(String id, ValueInput input) {
        return new CompareValue(id, input.read("comparison", Comparison.CODEC).orElse(Comparison.EQUAL));
    }

    @Override
    public CompareValue copy() {
        return copyExternals(new CompareValue(id, comparison));
    }

    // 1 = 1, with a Number block in each hole
    public static CompareValue createDefault() {
        return new CompareValue(null, Comparison.EQUAL).withNumbers();
    }
}
