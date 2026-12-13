package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;

// Logic value block "Is empty": is empty [any value]. True when the value in its hole is nil (an empty hole, an unset
// or emptied variable, or a value block that found nothing); false for any present value including 0, false or "".
@ApiStatus.Internal
public final class IsEmptyValue extends InlineValue<Boolean> {
    public static final ExternalSetting<Object> INPUT =
            new ExternalSetting<>("input", "npc_assembler.editor.line.is_empty_input", ValueType.ANY);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(INPUT);

    public IsEmptyValue(String id) {
        super(id);
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.is_empty";
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @Override
    public @Nullable Boolean preview() {
        if (input(INPUT.key()) == null) {
            return true;
        }
        return previewOf(INPUT, null) == null ? null : false;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.IS_EMPTY_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    static IsEmptyValue read(String id, ValueInput input) {
        return new IsEmptyValue(id);
    }

    @Override
    public IsEmptyValue copy() {
        return copyExternals(new IsEmptyValue(id));
    }

    public static IsEmptyValue createDefault() {
        return new IsEmptyValue(null);
    }
}
