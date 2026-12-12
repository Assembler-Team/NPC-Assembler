package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

// "If": If [logic] / Else if [logic] ... / Else. Runs the blocks of the first output whose logic hole is true, or
// the last output (Else) when none is; then goes on under the block. Each condition's hole is on its output's bar
// and is always there (an empty hole counts as false).
@ApiStatus.Internal
public final class IfCondition extends Program {
    public static final int MAX_CONDITIONS = 10;
    private static final List<ExternalSetting<Boolean>> CONDITION_SETTINGS = new ArrayList<>();

    static {
        for (int i = 0; i < MAX_CONDITIONS; i++) {
            CONDITION_SETTINGS.add(new ExternalSetting<>("condition_" + i,
                    i == 0 ? "npc_assembler.editor.if_line" : "npc_assembler.editor.else_if_line", ValueType.BOOLEAN));
        }
    }

    // one per condition, then Else
    public final List<List<Program>> branches = new ArrayList<>();

    public IfCondition(String id, int conditions) {
        super(id);
        int count = Mth.clamp(conditions, 1, MAX_CONDITIONS);
        for (int i = 0; i < count; i++) {
            branches.add(new ArrayList<>());
            setExternal(condition(i).key(), true);
        }
        branches.add(new ArrayList<>()); // Else
    }

    public static IfCondition createDefault() {
        return new IfCondition(null, 1);
    }

    public static ExternalSetting<Boolean> condition(int index) {
        return CONDITION_SETTINGS.get(index);
    }

    public int conditionCount() {
        return branches.size() - 1;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.IF_CONDITION;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return new ArrayList<>(CONDITION_SETTINGS.subList(0, conditionCount()));
    }

    @Override
    public int externalBranch(ExternalSetting<?> setting) {
        return CONDITION_SETTINGS.indexOf(setting); // each condition's hole on its own bar
    }

    @Override
    public int branchCount() {
        return branches.size();
    }

    @Override
    public List<Program> branch(int index) {
        return branches.get(index);
    }

    @Override
    public Component branchLabel(int index) {
        return Component.translatable(index == conditionCount() ? "npc_assembler.editor.else_line"
                : index == 0 ? "npc_assembler.editor.if_line" : "npc_assembler.editor.else_if_line");
    }

    @Override
    public String branchKey(int index) {
        return index == conditionCount() ? "else" : "if_" + index;
    }

    public boolean canAddCondition() {
        return conditionCount() < MAX_CONDITIONS;
    }

    public boolean canRemoveCondition() {
        return conditionCount() > 1;
    }

    // Adds an "Else if" output just above Else.
    public void addCondition() {
        if (canAddCondition()) {
            int index = conditionCount();
            branches.add(index, new ArrayList<>());
            setExternal(condition(index).key(), true);
        }
    }

    // Removes the last "Else if" output, its blocks and its condition.
    public void removeCondition() {
        if (canRemoveCondition()) {
            int index = conditionCount() - 1;
            branches.remove(index);
            setExternal(condition(index).key(), false);
        }
    }

    @Override
    protected void write(ValueOutput output) {
        output.putInt("conditions", conditionCount());
        writeBranches(output);
    }

    static IfCondition read(String id, ValueInput input) {
        IfCondition block = new IfCondition(id, input.getIntOr("conditions", 1));
        block.readBranches(input);
        return block;
    }

    @Override
    public IfCondition copy() {
        IfCondition copy = new IfCondition(id, conditionCount());
        for (int i = 0; i < branches.size(); i++) {
            copy.branches.get(i).addAll(copyList(branches.get(i)));
        }
        return copyExternals(copy);
    }
}
