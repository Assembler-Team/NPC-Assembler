package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

/**
 * Runs the blocks under an {@link AppendixStart} block, then goes on with the block below this one. Does nothing when
 * that appendix is gone.
 */
@ApiStatus.Internal
public final class GotoAppendix extends Program {
    // the id of the Appendix start block
    public String target;

    public GotoAppendix(String id, String target) {
        super(id);
        this.target = target;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.GOTO_APPENDIX;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("target", target);
    }

    static GotoAppendix read(String id, ValueInput input) {
        return new GotoAppendix(id, input.getStringOr("target", ""));
    }

    @Override
    public GotoAppendix copy() {
        return new GotoAppendix(id, target);
    }
}
