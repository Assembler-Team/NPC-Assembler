package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;

// Number value block "Math": function [number]. The one-number companion of Calculation: square root, round down
// (floor), round up (ceil), round, absolute value, picked in its panel like Calculation's operation. An empty hole
// counts as 0; the square root of a negative number gives 0 (like a division by 0 in Calculation).
@ApiStatus.Internal
public final class MathValue extends InlineValue<Double> {
    public enum Function implements StringRepresentable {
        SQUARE_ROOT("√"), FLOOR("floor"), CEIL("ceil"), ROUND("round"), ABSOLUTE("abs");

        public static final Codec<Function> CODEC = StringRepresentable.fromEnum(Function::values);

        public final String symbol;

        Function(String symbol) {
            this.symbol = symbol;
        }

        public double apply(double value) {
            return switch (this) {
                case SQUARE_ROOT -> value < 0 ? 0 : Math.sqrt(value);
                case FLOOR -> Math.floor(value);
                case CEIL -> Math.ceil(value);
                // halves up, like std:round
                case ROUND -> Math.floor(value + 0.5);
                case ABSOLUTE -> Math.abs(value);
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.math_function." + getSerializedName();
        }
    }

    public static final ExternalSetting<Double> INPUT = new ExternalSetting<>("input", "npc_assembler.editor.line.math_input", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(INPUT);

    public Function function;

    public MathValue(String id, Function function) {
        super(id);
        this.function = function;
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // the function's short name before the hole: √ / floor / ceil / round / abs
    @Override
    public Component prefix() {
        return Component.literal(function.symbol);
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public Double preview() {
        return NumberValue.clamp(function.apply(previewOf(INPUT, 0.0)));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.MATH_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("function", Function.CODEC, function);
    }

    static MathValue read(String id, ValueInput input) {
        return new MathValue(id, input.read("function", Function.CODEC).orElse(Function.SQUARE_ROOT));
    }

    @Override
    public MathValue copy() {
        return copyExternals(new MathValue(id, function));
    }

    // √ 9, with a Number block in the hole
    public static MathValue createDefault() {
        MathValue block = new MathValue(null, Function.SQUARE_ROOT);
        block.setInput(INPUT.key(), new NumberValue(null, 9));
        return block;
    }
}
