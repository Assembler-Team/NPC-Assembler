package net.to0pa.npc_assembler.api.block;

/**
 * A named output of a program block (see {@link net.to0pa.npc_assembler.api.block.Program#branchCount}).
 * {@link #index()} is the output's position in the block's branch list.
 */
public interface BlockOutput {
    int index();
}
