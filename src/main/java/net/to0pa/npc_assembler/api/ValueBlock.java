package net.to0pa.npc_assembler.api;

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
     * The value, read when the block holding it runs. {@code context} is null outside a running program.
     */
    public abstract T value(@Nullable BlockContext context);

    /**
     * The value given to the hole of {@code setting} (null when it is read some other way). By default the same as
     * {@link #value(BlockContext)}; a block can use the hole, e.g. to give the coordinate of its {@link ExternalSetting#axis()}.
     */
    public T value(@Nullable BlockContext context, @Nullable ExternalSetting<?> setting) {
        return value(context);
    }

    @Override
    public boolean isCap() {
        return true;
    }

    @Override
    public abstract ValueBlock<T> copy();
}
