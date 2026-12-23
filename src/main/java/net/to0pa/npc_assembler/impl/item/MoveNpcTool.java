package net.to0pa.npc_assembler.impl.item;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.server.NpcWalks;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

// The Move mode of the wand: right-click an NPC, then a block, to teleport it there. Its home moves too.
@ApiStatus.Internal
public class MoveNpcTool extends NpcTool {
    private static final String NPC_KEY = "npc";

    @Override
    protected String translationKey() {
        return "item.npc_assembler.npc_wand.mode.move";
    }

    @Override
    protected void pick(Entity npc, CompiledNpc program, CompoundTag data) {
        NbtAccess.putUuid(data, NPC_KEY, npc.getUUID());
    }

    @Override
    protected void place(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 feet, CompoundTag data, Component npcName) {
        Optional<Entity> found = NbtAccess.uuid(data, NPC_KEY).map(level::getEntity);
        if (found.isEmpty()) {
            player.displayClientMessage(Component.translatable("item.npc_assembler.npc_wand.mode.move.not_found", npcName), true);
            return;
        }
        Entity npc = found.get();
        Optional<CompiledNpc> program = NpcHolder.get(npc);
        if (program.isEmpty()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.not_npc"), true);
            return;
        }
        NpcWalks.teleport(npc, feet, null);
        if (program.get().info().hasHome) {
            // set after the teleport: a relative home is saved as an offset from where the entity stands
            CompiledNpc moved = program.get().copy();
            moved.info().setHome(pos.getX(), pos.getY(), pos.getZ());
            NpcHolder.set(npc, moved);
        }
        player.displayClientMessage(Component.translatable("item.npc_assembler.npc_wand.mode.move.done", npcName), true);
    }
}
