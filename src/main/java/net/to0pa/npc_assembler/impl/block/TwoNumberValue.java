package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// [number] op [number] (Calculation, Compare). An empty hole counts as 0.
@ApiStatus.Internal
public abstract class TwoNumberValue<T> extends InlineValue<T> {
    public static final ExternalSetting<Double> FIRST = new ExternalSetting<>("first", "npc_assembler.editor.line.first", ValueType.NUMBER);
    public static final ExternalSetting<Double> SECOND = new ExternalSetting<>("second", "npc_assembler.editor.line.second", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(FIRST, SECOND);

    protected TwoNumberValue(String id) {
        super(id);
        openHoles();
    }

    @Override
    public final List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public abstract String symbol();

    // Fills both holes with a Number block holding 1 (what the block starts with from the palette).
    @SuppressWarnings("unchecked")
    protected final <B extends TwoNumberValue<T>> B withNumbers() {
        B block = (B) this;
        block.setInput(FIRST.key(), NumberValue.createDefault());
        block.setInput(SECOND.key(), NumberValue.createDefault());
        return block;
    }
}
