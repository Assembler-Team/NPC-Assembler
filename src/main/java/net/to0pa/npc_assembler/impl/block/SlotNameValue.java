package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Text value blocks "Get block name" (name of [block]) and "Get item name" (name of [item]): the translated name,
// as a $<translation key> of the dialog markup, so each player sees it in their own language where the text is
// shown (dialog pages and answers). An empty hole gives no value.
@ApiStatus.Internal
public final class SlotNameValue extends InlineValue<String> {
    public static final ExternalSetting<ItemSpec> BLOCK_INPUT =
            new ExternalSetting<>("input", "npc_assembler.editor.line.name_block", BlockValue.TYPE);
    public static final ExternalSetting<ItemSpec> ITEM_INPUT =
            new ExternalSetting<>("input", "npc_assembler.editor.line.name_item", ItemValue.TYPE);
    private static final List<ExternalSetting<?>> BLOCK_SETTINGS = List.of(BLOCK_INPUT);
    private static final List<ExternalSetting<?>> ITEM_SETTINGS = List.of(ITEM_INPUT);

    // items, else blocks
    public final boolean items;

    private SlotNameValue(String id, boolean items) {
        super(id);
        this.items = items;
        openHoles();
    }

    public static SlotNameValue createBlock() {
        return new SlotNameValue(null, false);
    }

    public static SlotNameValue createItem() {
        return new SlotNameValue(null, true);
    }

    static SlotNameValue readBlock(String id, ValueInput input) {
        return new SlotNameValue(id, false);
    }

    static SlotNameValue readItem(String id, ValueInput input) {
        return new SlotNameValue(id, true);
    }

    public ExternalSetting<ItemSpec> input() {
        return items ? ITEM_INPUT : BLOCK_INPUT;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return items ? ITEM_SETTINGS : BLOCK_SETTINGS;
    }

    @Override
    public String prefixKey() {
        return items ? "npc_assembler.editor.item_name_value" : "npc_assembler.editor.block_name_value";
    }

    @Override
    public ValueType<String> valueType() {
        return ValueType.TEXT;
    }

    @Override
    public BlockKind kind() {
        return items ? BlockKinds.ITEM_NAME_VALUE : BlockKinds.BLOCK_NAME_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    @Override
    public SlotNameValue copy() {
        return copyExternals(new SlotNameValue(id, items));
    }
}
