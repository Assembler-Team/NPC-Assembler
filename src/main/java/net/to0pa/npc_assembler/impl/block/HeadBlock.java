package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.NpcProgram;
import org.jetbrains.annotations.ApiStatus;

/**
 * A block that heads a stack of its own on the canvas: nothing snaps above it, it never snaps into another stack, and
 * the blocks under it run although they are not under the NPC block.
 */
@ApiStatus.Internal
public interface HeadBlock {
    static boolean heads(NpcProgram.LooseStack stack) {
        return !stack.blocks.isEmpty() && stack.blocks.get(0) instanceof HeadBlock;
    }
}
