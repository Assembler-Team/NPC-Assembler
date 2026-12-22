package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The head of an appendix: blocks that run when a {@link GotoAppendix} block sends the chat to them. After the last
 * one, the chat goes on after that Execute appendix block.
 */
@ApiStatus.Internal
public final class AppendixStart extends Program implements HeadBlock {
    public static final int MAX_NAME_LENGTH = 32;

    public String name;

    public AppendixStart(String id, String name) {
        super(id);
        this.name = name;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.APPENDIX_START;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("name", name);
    }

    static AppendixStart read(String id, ValueInput input) {
        return new AppendixStart(id, input.getStringOr("name", ""));
    }

    @Override
    public AppendixStart copy() {
        return new AppendixStart(id, name);
    }

    /**
     * The stacks headed by an Appendix start block, in canvas order.
     */
    public static List<NpcProgram.LooseStack> stacks(NpcProgram program) {
        List<NpcProgram.LooseStack> stacks = new ArrayList<>();
        for (NpcProgram.LooseStack stack : program.loose) {
            if (!stack.blocks.isEmpty() && stack.blocks.get(0) instanceof AppendixStart) {
                stacks.add(stack);
            }
        }
        return stacks;
    }

    public static List<AppendixStart> all(NpcProgram program) {
        return stacks(program).stream().map(stack -> (AppendixStart) stack.blocks.get(0)).toList();
    }

    public static Optional<AppendixStart> find(NpcProgram program, String id) {
        return all(program).stream().filter(appendix -> appendix.id.equals(id)).findFirst();
    }
}
