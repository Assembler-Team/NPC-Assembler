package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Logic value block "Not": not [logic]. True when the Logic value in its hole is false (an empty hole counts as false,
// so it gives true).
@ApiStatus.Internal
public final class NotValue extends InlineValue<Boolean> {
    public static final ExternalSetting<Boolean> INPUT = new ExternalSetting<>("input", "npc_assembler.editor.line.not_input", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(INPUT);

    public NotValue(String id) {
        super(id);
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.not";
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @Override
    public Boolean preview() {
        return !previewOf(INPUT, false);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.NOT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    static NotValue read(String id, ValueInput input) {
        return new NotValue(id);
    }

    @Override
    public NotValue copy() {
        return copyExternals(new NotValue(id));
    }

    public static NotValue createDefault() {
        return new NotValue(null);
    }
}
