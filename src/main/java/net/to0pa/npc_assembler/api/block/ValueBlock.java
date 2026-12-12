package net.to0pa.npc_assembler.api.block;

import net.to0pa.npc_assembler.api.value.ValueType;
import org.jspecify.annotations.Nullable;

/**
 * A block that gives a value instead of running: it goes in the hole of an external setting
 * (see {@link ExternalSetting}), or lies loose on the canvas. Nothing can be attached under it.
 */
public abstract class ValueBlock<T> extends Program {
    protected ValueBlock(String id) {
        super(id);
    }

    public abstract ValueType<T> valueType();

    /**
     * Writes how the value is computed when the block holding it runs, usually a {@link BlockCompiler#call}. Null
     * (the default) when there is none: the setting then keeps its own value.
     */
    public @Nullable ProgramValue compileValue(BlockCompiler compiler) {
        return null;
    }

    /**
     * The value as far as it is known without running the program, or null. The editor puts it back into the setting
     * when the value block is taken out. A constant value block returns its constant here.
     */
    public @Nullable T preview() {
        return null;
    }

    @Override
    public boolean isCap() {
        return true;
    }

    @Override
    public abstract ValueBlock<T> copy();
}
