package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// A value block with an item slot (Item, Block): it holds an item, shown in its slot on the canvas.
@ApiStatus.Internal
public abstract class SlotValue extends ValueBlock<ItemSpec> {
    public final ItemSpec item;

    protected SlotValue(String id, ItemSpec item) {
        super(id);
        this.item = item;
    }

    // Whether values of this type come from a value block with an item slot (taller, so their lines are too).
    public static boolean isSlotType(ValueType<?> type) {
        return type == ItemValue.TYPE || type == BlockValue.TYPE;
    }

    @Override
    public ItemSpec preview() {
        return item;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("item", ItemSpec.CODEC, item);
    }
}
