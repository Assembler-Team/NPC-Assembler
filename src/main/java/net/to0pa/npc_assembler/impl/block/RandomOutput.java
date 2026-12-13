package net.to0pa.npc_assembler.impl.block;

import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

// Picks one of its outputs at random, runs its blocks, then continues.
@ApiStatus.Internal
public final class RandomOutput extends Program {
    public static final int MIN_OUTPUTS = 2;
    public static final int MAX_OUTPUTS = 10;

    public final List<List<Program>> branches = new ArrayList<>();

    public RandomOutput(String id, int outputs) {
        super(id);
        int count = clampOutputs(outputs);
        for (int i = 0; i < count; i++) {
            branches.add(new ArrayList<>());
        }
    }

    public static RandomOutput createDefault() {
        return new RandomOutput(null, MIN_OUTPUTS);
    }

    public static int clampOutputs(int outputs) {
        return Mth.clamp(outputs, MIN_OUTPUTS, MAX_OUTPUTS);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.RANDOM_OUTPUT;
    }

    @Override
    public int branchCount() {
        return branches.size();
    }

    @Override
    public List<Program> branch(int index) {
        return branches.get(index);
    }

    public boolean canAddOutput() {
        return branches.size() < MAX_OUTPUTS;
    }

    public boolean canRemoveOutput() {
        return branches.size() > MIN_OUTPUTS;
    }

    public void addOutput() {
        if (canAddOutput()) {
            branches.add(new ArrayList<>());
        }
    }

    // Removes the last output and the blocks inside it.
    public void removeOutput() {
        if (canRemoveOutput()) {
            branches.remove(branches.size() - 1);
        }
    }

    @Override
    protected void write(ValueOutput output) {
        output.putInt("outputs", branches.size());
        writeBranches(output);
    }

    static RandomOutput read(String id, ValueInput input) {
        RandomOutput block = new RandomOutput(id, input.getIntOr("outputs", MIN_OUTPUTS));
        block.readBranches(input);
        return block;
    }

    @Override
    public RandomOutput copy() {
        RandomOutput copy = new RandomOutput(id, branches.size());
        for (int i = 0; i < branches.size(); i++) {
            copy.branches.get(i).addAll(copyList(branches.get(i)));
        }

        return copy;
    }
}
