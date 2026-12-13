package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// Value block "Text": a piece of text (with the dialog markup), e.g. a dialog page.
@ApiStatus.Internal
public final class TextValue extends ValueBlock<String> {
    public static final int MAX_LENGTH = Dialog.MAX_PAGE_LENGTH;

    public String text;

    public TextValue(String id, String text) {
        super(id);
        this.text = text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
    }

    @Override
    public ValueType<String> valueType() {
        return ValueType.TEXT;
    }

    @Override
    public String preview() {
        return text;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.TEXT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("text", text);
    }

    static TextValue read(String id, ValueInput input) {
        return new TextValue(id, input.getStringOr("text", ""));
    }

    @Override
    public TextValue copy() {
        return new TextValue(id, text);
    }

    public static TextValue createDefault() {
        return new TextValue(null, "text");
    }
}
