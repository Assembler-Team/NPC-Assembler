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

// "Loop": runs the blocks of its one output `times` times (at most MAX_TIMES), then goes on under the block. Drawn
// like Condition: no title row, its output's bar ("Repeat 3 times") is its top row. The count can be made external:
// the bar then shows "Repeat [number]" (a Number value is rounded down; an empty hole uses `times`, like other blocks).
@ApiStatus.Internal
public final class Loop extends Program {
    public static final int MAX_TIMES = 1000;
    public static final int DEFAULT_TIMES = 3;
    public static final ExternalSetting<Double> TIMES_SETTING = new ExternalSetting<>("times", "npc_assembler.editor.loop_line", ValueType.NUMBER);

    public final List<Program> body = new ArrayList<>();
    public int times;

    public Loop(String id, int times) {
        super(id);
        this.times = clampTimes(times);
    }

    public static Loop createDefault() {
        return new Loop(null, DEFAULT_TIMES);
    }

    public static int clampTimes(int times) {
        return Mth.clamp(times, 0, MAX_TIMES);
    }

    // a count from a Number value block: rounded down, like the compiled loop does
    public static int clampTimes(double times) {
        return Double.isNaN(times) ? 0 : (int) Math.floor(Mth.clamp(times, 0, MAX_TIMES));
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        return setting == TIMES_SETTING ? (double) times : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == TIMES_SETTING && value instanceof Double number) {
            times = clampTimes(number);
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.LOOP;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return List.of(TIMES_SETTING);
    }

    @Override
    public int externalBranch(ExternalSetting<?> setting) {
        return setting == TIMES_SETTING ? 0 : -1; // the hole is on the output's bar
    }

    @Override
    public int branchCount() {
        return 1;
    }

    @Override
    public List<Program> branch(int index) {
        return body;
    }

    @Override
    public Component branchLabel(int index) {
        // while the count is external its hole follows "Repeat" on this bar
        return isExternal(TIMES_SETTING.key()) ? Component.translatable("npc_assembler.editor.loop_line")
                : Component.translatable("npc_assembler.editor.loop_times", times);
    }

    @Override
    public String branchKey(int index) {
        return "body";
    }

    @Override
    protected void write(ValueOutput output) {
        output.putInt("times", times);
        writeBranches(output);
    }

    static Loop read(String id, ValueInput input) {
        Loop block = new Loop(id, input.getIntOr("times", DEFAULT_TIMES));
        block.readBranches(input);
        return block;
    }

    @Override
    public Loop copy() {
        Loop copy = new Loop(id, times);
        copy.body.addAll(copyList(body));
        return copyExternals(copy);
    }
}
