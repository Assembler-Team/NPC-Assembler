package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Block value block "ID to block" (block from id [text]) and Item value block "ID to item" (item from id [text]):
// the block or item (one of it) whose id is the text, like "minecraft:stone" or "stone". A text that is no
// block / item id gives no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class IdToSlotValue extends InlineValue<ItemSpec> {
    public static final ExternalSetting<String> INPUT =
            new ExternalSetting<>("id", "npc_assembler.editor.line.id_text", ValueType.TEXT);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(INPUT);

    // items, else blocks
    public final boolean items;

    private IdToSlotValue(String id, boolean items) {
        super(id);
        this.items = items;
        openHoles();
    }

    public static IdToSlotValue createBlock() {
        return new IdToSlotValue(null, false);
    }

    public static IdToSlotValue createItem() {
        return new IdToSlotValue(null, true);
    }

    static IdToSlotValue readBlock(String id, ValueInput input) {
        return new IdToSlotValue(id, false);
    }

    static IdToSlotValue readItem(String id, ValueInput input) {
        return new IdToSlotValue(id, true);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String prefixKey() {
        return items ? "npc_assembler.editor.id_to_item_value" : "npc_assembler.editor.id_to_block_value";
    }

    @Override
    public ValueType<ItemSpec> valueType() {
        return items ? ItemValue.TYPE : BlockValue.TYPE;
    }

    @Override
    public BlockKind kind() {
        return items ? BlockKinds.ID_TO_ITEM_VALUE : BlockKinds.ID_TO_BLOCK_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    @Override
    public IdToSlotValue copy() {
        return copyExternals(new IdToSlotValue(id, items));
    }
}
