package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

/**
 * An extra way to start the chat: the head of a stack on the canvas (nothing snaps above it). The blocks under it run
 * when its trigger happens, as their own entry point of the module (see ProgramCompiler). Added with the NPC block's
 * "Add trigger" button, not from the palette.
 */
@ApiStatus.Internal
public final class TriggerBlock extends Program implements HeadBlock {
    public final ChatTrigger trigger;

    public TriggerBlock(String id, ChatTrigger trigger) {
        super(id);
        this.trigger = trigger;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.TRIGGER;
    }

    @Override
    protected void write(ValueOutput output) {
        // in its own compound: the block itself already has a "type"
        trigger.write(output.child("trigger"));
    }

    static TriggerBlock read(String id, ValueInput input) {
        return new TriggerBlock(id, input.child("trigger").map(ChatTrigger::read).orElseGet(ChatTrigger::new));
    }

    @Override
    public TriggerBlock copy() {
        return new TriggerBlock(id, trigger.copy());
    }

    public static TriggerBlock createDefault() {
        return new TriggerBlock(null, new ChatTrigger());
    }
}
