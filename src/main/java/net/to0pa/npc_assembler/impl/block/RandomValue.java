package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

// Value block "Random number": random min to max, a whole number from min to max, both included (each read gives a
// new one). min and max are set in its popup; each has its own coin that turns it into a Number hole inside the block
// (random [min] to 10). A number from a hole is rounded; min and max may be given in either order; an empty hole
// counts as 0.
@ApiStatus.Internal
public final class RandomValue extends InlineValue<Double> {
    public static final ExternalSetting<Double> MIN = new ExternalSetting<>("min", "npc_assembler.editor.line.random_min", ValueType.NUMBER);
    public static final ExternalSetting<Double> MAX = new ExternalSetting<>("max", "npc_assembler.editor.line.random_max", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(MIN, MAX);

    public int min;
    public int max;

    public RandomValue(String id, int min, int max) {
        super(id);
        this.min = clamp(min);
        this.max = clamp(max);
    }

    public static int clamp(double number) {
        return (int) Math.round(NumberValue.clamp(number));
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // shown inside the block once min or max is external (the other one as text); else a plain block with its summary
    @Override
    public List<ExternalSetting<?>> holes() {
        return hasExternal() ? SETTINGS : List.of();
    }

    @Override
    public @Nullable String inlineText(ExternalSetting<?> setting) {
        return setting == MIN ? Integer.toString(min) : setting == MAX ? Integer.toString(max) : null;
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.random_value";
    }

    @Override
    public Component symbolText() {
        return Component.translatable("npc_assembler.editor.random_value_to");
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == MIN) {
            return (double) min;
        }
        return setting == MAX ? (double) max : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (value instanceof Double number) {
            if (setting == MIN) {
                min = clamp(number);
            } else if (setting == MAX) {
                max = clamp(number);
            }
        }
    }

    @Override
    public Double preview() {
        long a = clamp(previewOf(MIN, (double) min));
        long b = clamp(previewOf(MAX, (double) max));
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        // nextLong's bound is exclusive: + 1 includes the max
        return (double) ThreadLocalRandom.current().nextLong(low, high + 1);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.RANDOM_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putInt("min", min);
        output.putInt("max", max);
    }

    static RandomValue read(String id, ValueInput input) {
        return new RandomValue(id, input.getIntOr("min", 1), input.getIntOr("max", 10));
    }

    @Override
    public RandomValue copy() {
        return copyExternals(new RandomValue(id, min, max));
    }

    // random 1 to 10, both internal
    public static RandomValue createDefault() {
        return new RandomValue(null, 1, 10);
    }
}
