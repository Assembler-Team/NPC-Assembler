package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import org.jetbrains.annotations.ApiStatus;

// Value block "Block": a block, by its block id in item.id (water and fire included, which have no item).
@ApiStatus.Internal
public final class BlockValue extends SlotValue {
    public static final ValueType<ItemSpec> TYPE = ValueType.BLOCK;

    public BlockValue(String id, ItemSpec item) {
        super(id, item);
    }

    @Override
    public ValueType<ItemSpec> valueType() {
        return TYPE;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.BLOCK_VALUE;
    }

    // whether the id names a block (any block, also ones without an item like water or fire)
    public boolean isBlock() {
        net.minecraft.resources.ResourceLocation key = net.minecraft.resources.ResourceLocation.tryParse(item.id);
        return key != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(key);
    }

    static BlockValue read(String id, ValueInput input) {
        return new BlockValue(id, input.read("item", ItemSpec.CODEC).orElseGet(() -> new ItemSpec("minecraft:stone", 1, null)));
    }

    @Override
    public BlockValue copy() {
        return new BlockValue(id, item.copy());
    }

    public static BlockValue createDefault() {
        return new BlockValue(null, new ItemSpec("minecraft:stone", 1, null));
    }
}
