package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import org.jetbrains.annotations.ApiStatus;

// Value block "Item": an item (with its amount and data).
@ApiStatus.Internal
public final class ItemValue extends SlotValue {
    public static final ValueType<ItemSpec> TYPE = ValueType.ITEM;

    public ItemValue(String id, ItemSpec item) {
        super(id, item);
    }

    @Override
    public ValueType<ItemSpec> valueType() {
        return TYPE;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.ITEM_VALUE;
    }

    static ItemValue read(String id, ValueInput input) {
        return new ItemValue(id, input.read("item", ItemSpec.CODEC).orElseGet(() -> new ItemSpec("minecraft:apple", 1, null)));
    }

    @Override
    public ItemValue copy() {
        return new ItemValue(id, item.copy());
    }

    public static ItemValue createDefault() {
        return new ItemValue(null, new ItemSpec("minecraft:apple", 1, null));
    }
}
