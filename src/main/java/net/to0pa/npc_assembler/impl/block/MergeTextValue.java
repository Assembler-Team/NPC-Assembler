package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Text value block "Merge text": merge [text] with [text], the first text followed by the second one (nothing added
// between them). An empty hole counts as no text.
@ApiStatus.Internal
public final class MergeTextValue extends InlineValue<String> {
    public static final ExternalSetting<String> FIRST = new ExternalSetting<>("first", "npc_assembler.editor.line.first_text", ValueType.TEXT);
    public static final ExternalSetting<String> SECOND = new ExternalSetting<>("second", "npc_assembler.editor.line.second_text", ValueType.TEXT);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(FIRST, SECOND);

    public MergeTextValue(String id) {
        super(id);
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.merge_text_value";
    }

    @Override
    public Component symbolText() {
        return Component.translatable("npc_assembler.editor.merge_text_value_with");
    }

    @Override
    public ValueType<String> valueType() {
        return ValueType.TEXT;
    }

    @Override
    public String preview() {
        String merged = previewOf(FIRST, "") + previewOf(SECOND, "");
        return merged.length() > TextValue.MAX_LENGTH ? merged.substring(0, TextValue.MAX_LENGTH) : merged;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.MERGE_TEXT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    static MergeTextValue read(String id, ValueInput input) {
        return new MergeTextValue(id);
    }

    @Override
    public MergeTextValue copy() {
        return copyExternals(new MergeTextValue(id));
    }

    // "Hello " + "world", a Text block in each hole
    public static MergeTextValue createDefault() {
        MergeTextValue block = new MergeTextValue(null);
        block.setInput(FIRST.key(), new TextValue(null, "Hello "));
        block.setInput(SECOND.key(), new TextValue(null, "world"));
        return block;
    }
}
