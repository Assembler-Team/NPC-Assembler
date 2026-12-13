package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

// What a narrator (a dialog with no entity, see impl.server.Narrators) may use: no block that needs the NPC's entity
// (BlockKind#needsEntity), and no block aimed at "The NPC". The narrator editor grays the others out and hides the
// options that are about the NPC; the server refuses to save a narrator that still has one.
@ApiStatus.Internal
public final class NarratorRules {
    // the save problem (see ClientboundSaveResult) of a narrator with a block it can't use; its detail is the block's
    // name key
    public static final String INCOMPATIBLE_PROBLEM = "npc_assembler.narrators.incompatible_block";
    private NarratorRules() {}

    public static boolean compatible(BlockKind kind) {
        return !kind.needsEntity;
    }

    // the block itself, not what is in its holes
    public static boolean compatible(Program block) {
        if (!compatible(block.kind())) {
            return false;
        }
        return !(block instanceof TargetHolder holder) || holder.target() != DataCondition.Target.NPC
                || block.input(DataCondition.ENTITY_SETTING.key()) != null;
    }

    // The first block (value blocks in holes included) a narrator can't use, if any.
    public static Optional<Program> firstIncompatible(NpcProgram program) {
        AtomicReference<Program> found = new AtomicReference<>();
        program.forEachBlock(block -> {
            if (found.get() == null) {
                find(block, found);
            }
        });
        return Optional.ofNullable(found.get());
    }

    // The block, the value blocks in its holes and every block in its outputs (e.g. pinned blocks) can be used.
    public static boolean deepCompatible(Program block) {
        AtomicReference<Program> found = new AtomicReference<>();
        find(block, found);
        for (int i = 0; i < block.branchCount() && found.get() == null; i++) {
            for (Program child : block.branch(i)) {
                if (!deepCompatible(child)) {
                    return false;
                }
            }
        }
        return found.get() == null;
    }

    private static void find(Program block, AtomicReference<Program> found) {
        if (!compatible(block)) {
            found.set(block);
            return;
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null && found.get() == null) {
                find(value, found);
            }
        }
    }

    // Turns the NPC options of a new block (and the value blocks in its holes) into ones a narrator can use: The NPC
    // becomes The player, and the NPC's look/swing and held item are switched off.
    public static void adapt(Program block) {
        if (block instanceof TargetHolder holder && holder.target() == DataCondition.Target.NPC
                && block.input(DataCondition.ENTITY_SETTING.key()) == null) {
            holder.setTarget(DataCondition.Target.PLAYER);
        }
        if (block instanceof WorldBlock world) {
            world.lookAndSwing = false;
            if (world.isExternal(WorldBlock.LOOK_SETTING.key())) {
                world.setExternal(WorldBlock.LOOK_SETTING.key(), false);
            }
        }
        if (block instanceof PlaceBlock place) {
            place.useHeldItem = false;
            if (place.isExternal(PlaceBlock.HELD_SETTING.key())) {
                place.setExternal(PlaceBlock.HELD_SETTING.key(), false);
            }
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null) {
                adapt(value);
            }
        }
        for (int i = 0; i < block.branchCount(); i++) {
            for (Program child : block.branch(i)) {
                adapt(child);
            }
        }
    }
}
