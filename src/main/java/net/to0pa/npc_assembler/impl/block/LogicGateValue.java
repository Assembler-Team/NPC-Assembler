package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Logic value blocks "And" / "Or": [logic] and [logic], [logic] or [logic]. And is true when both Logic values are
// true, Or when at least one is. An empty hole counts as false. The second hole is only read when the first does not
// already decide the result.
@ApiStatus.Internal
public final class LogicGateValue extends InlineValue<Boolean> {
    public static final ExternalSetting<Boolean> FIRST = new ExternalSetting<>("first", "npc_assembler.editor.line.first_logic", ValueType.BOOLEAN);
    public static final ExternalSetting<Boolean> SECOND = new ExternalSetting<>("second", "npc_assembler.editor.line.second_logic", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(FIRST, SECOND);

    // true: And, false: Or (two block kinds sharing this class)
    public final boolean and;

    private LogicGateValue(String id, boolean and) {
        super(id);
        this.and = and;
        openHoles();
    }

    public static LogicGateValue and(String id) {
        return new LogicGateValue(id, true);
    }

    public static LogicGateValue or(String id) {
        return new LogicGateValue(id, false);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public Component symbolText() {
        return Component.translatable(and ? "npc_assembler.editor.and" : "npc_assembler.editor.or");
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    public boolean test(boolean first, boolean second) {
        return and ? first && second : first || second;
    }

    @Override
    public Boolean preview() {
        return test(previewOf(FIRST, false), previewOf(SECOND, false));
    }

    @Override
    public BlockKind kind() {
        return and ? BlockKinds.AND_VALUE : BlockKinds.OR_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    static LogicGateValue readAnd(String id, ValueInput input) {
        return and(id);
    }

    static LogicGateValue readOr(String id, ValueInput input) {
        return or(id);
    }

    @Override
    public LogicGateValue copy() {
        return copyExternals(new LogicGateValue(id, and));
    }

    // true and true / true or false, a Logic block in each hole
    public static LogicGateValue createAnd() {
        return withLogic(and(null), true, true);
    }

    public static LogicGateValue createOr() {
        return withLogic(or(null), true, false);
    }

    private static LogicGateValue withLogic(LogicGateValue block, boolean first, boolean second) {
        block.setInput(FIRST.key(), new BooleanValue(null, first));
        block.setInput(SECOND.key(), new BooleanValue(null, second));
        return block;
    }
}
