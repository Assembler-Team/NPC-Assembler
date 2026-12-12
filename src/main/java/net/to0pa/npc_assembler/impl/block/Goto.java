package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class Goto extends Program {
    public String target;

    public Goto(String id, String target) {
        super(id);
        this.target = target;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.GOTO;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("target", target);
    }

    static Goto read(String id, ValueInput input) {
        return new Goto(id, input.getStringOr("target", ""));
    }

    @Override
    public Goto copy() {
        return new Goto(id, target);
    }

}
