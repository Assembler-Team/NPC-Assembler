package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

// Logic value blocks "Compare blocks" ([block] = [block]) and "Compare items" ([item] = [item], optionally with the
// items' data too). An empty hole never matches.
@ApiStatus.Internal
public final class CompareSlotValue extends InlineValue<Boolean> {
    private static final ExternalSetting<ItemSpec> FIRST_BLOCK = new ExternalSetting<>("first", "npc_assembler.editor.line.first_block", BlockValue.TYPE);
    private static final ExternalSetting<ItemSpec> SECOND_BLOCK = new ExternalSetting<>("second", "npc_assembler.editor.line.second_block", BlockValue.TYPE);
    private static final ExternalSetting<ItemSpec> FIRST_ITEM = new ExternalSetting<>("first", "npc_assembler.editor.line.first_item", ItemValue.TYPE);
    private static final ExternalSetting<ItemSpec> SECOND_ITEM = new ExternalSetting<>("second", "npc_assembler.editor.line.second_item", ItemValue.TYPE);
    private static final List<ExternalSetting<?>> BLOCK_SETTINGS = List.of(FIRST_BLOCK, SECOND_BLOCK);
    private static final List<ExternalSetting<?>> ITEM_SETTINGS = List.of(FIRST_ITEM, SECOND_ITEM);

    // items, else blocks
    public final boolean items;
    // items only: also compare their data (components / NBT), not only what item they are
    public boolean checkData;

    private CompareSlotValue(String id, boolean items, boolean checkData) {
        super(id);
        this.items = items;
        this.checkData = checkData;
        openHoles();
    }

    public static CompareSlotValue blocks(String id) {
        return new CompareSlotValue(id, false, false);
    }

    public static CompareSlotValue items(String id, boolean checkData) {
        return new CompareSlotValue(id, true, checkData);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return items ? ITEM_SETTINGS : BLOCK_SETTINGS;
    }

    @Override
    public String symbol() {
        return "=";
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @SuppressWarnings("unchecked")
    @Override
    public Boolean preview() {
        List<ExternalSetting<?>> settings = externalSettings();
        ItemSpec a = previewOf((ExternalSetting<ItemSpec>) settings.get(0), null);
        ItemSpec b = previewOf((ExternalSetting<ItemSpec>) settings.get(1), null);
        if (a == null || b == null) {
            return false;
        }
        return items && checkData ? sameItemAndData(a, b, null) : Trade.sameId(a.id, b.id);
    }

    /**
     * Whether two items are the same one with the same data.
     */
    public static boolean sameItemAndData(ItemSpec a, ItemSpec b, @Nullable BlockContext context) {
        if (!Trade.sameId(a.id, b.id)) {
            return false;
        }
        if (a.data == null && b.data == null) {
            return true;
        }
        if (context == null) {
            return Objects.equals(a.data, b.data);
        }
        ItemStack first = a.stack(context.level().registryAccess());
        ItemStack second = b.stack(context.level().registryAccess());
        //? if >=1.21 {
        return ItemStack.isSameItemSameComponents(first, second);
        //?} else {
        /*return ItemStack.isSameItemSameTags(first, second);
         *///?}
    }

    @Override
    public BlockKind kind() {
        return items ? BlockKinds.COMPARE_ITEM_VALUE : BlockKinds.COMPARE_BLOCK_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        if (items) {
            output.putBoolean("check_data", checkData);
        }
    }

    static CompareSlotValue readBlocks(String id, ValueInput input) {
        return blocks(id);
    }

    static CompareSlotValue readItems(String id, ValueInput input) {
        return items(id, input.getBooleanOr("check_data", false));
    }

    @Override
    public CompareSlotValue copy() {
        return copyExternals(new CompareSlotValue(id, items, checkData));
    }

    // stone = stone / emerald = emerald, with a value block in each hole
    public static CompareSlotValue createBlocks() {
        CompareSlotValue block = blocks(null);
        block.setInput(FIRST_BLOCK.key(), BlockValue.createDefault());
        block.setInput(SECOND_BLOCK.key(), BlockValue.createDefault());
        return block;
    }

    public static CompareSlotValue createItems() {
        CompareSlotValue block = items(null, false);
        block.setInput(FIRST_ITEM.key(), ItemValue.createDefault());
        block.setInput(SECOND_ITEM.key(), ItemValue.createDefault());
        return block;
    }
}
