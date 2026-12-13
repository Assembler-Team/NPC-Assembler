package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.vm.Values;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;

// Text value block "Convert to text": text [any value]. Like Not, one hole that it changes the value of, but the
// hole takes a value block of any type (ValueType.ANY) and gives it as text: a number without a trailing .0,
// true / false, a text as it is, a block's id, an item's id. An empty hole (or a value block that finds
// nothing) gives an empty text.
@ApiStatus.Internal
public final class ConvertTextValue extends InlineValue<String> {
    public static final ExternalSetting<Object> INPUT =
            new ExternalSetting<>("input", "npc_assembler.editor.line.convert_text_input", ValueType.ANY);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(INPUT);

    public ConvertTextValue(String id) {
        super(id);
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.convert_text_value";
    }

    @Override
    public ValueType<String> valueType() {
        return ValueType.TEXT;
    }

    // the text of a constant in the hole (a value block that is only known while the program runs: none)
    @Override
    public @Nullable String preview() {
        if (input(INPUT.key()) == null) {
            return "";
        }
        Object value = previewOf(INPUT, null);
        if (value == null) {
            return null;
        }
        if (value instanceof ItemSpec item) {
            return item.id;
        }
        if (value instanceof Wait.Unit unit) {
            return Long.toString(unit.ticks);
        }
        if (value instanceof String || value instanceof Double || value instanceof Long || value instanceof Boolean) {
            return Values.text(value);
        }
        return value.toString();
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.CONVERT_TEXT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    static ConvertTextValue read(String id, ValueInput input) {
        return new ConvertTextValue(id);
    }

    @Override
    public ConvertTextValue copy() {
        return copyExternals(new ConvertTextValue(id));
    }

    public static ConvertTextValue createDefault() {
        return new ConvertTextValue(null);
    }
}
