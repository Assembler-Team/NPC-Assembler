package net.to0pa.npc_assembler.impl.item;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.server.Authoring;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Optional;

// The Copy mode of the wand: right-click an NPC to copy it, then blocks to place copies (fresh counters, home kept relative).
@ApiStatus.Internal
public class CopyNpcTool extends NpcTool {
    private static final String ENTITY_KEY = "entity";
    private static final String PROGRAM_KEY = "program";
    private static final String HOME_OFFSET_KEY = "home_offset";
    // Entity data that must not be copied: the copy gets its own UUID, no riders or leash.
    private static final List<String> SKIPPED_ENTITY_KEYS = List.of("UUID", "Passengers", "Leash", "leash");

    @Override
    protected String translationKey() {
        return "item.npc_assembler.npc_wand.mode.copy";
    }

    @Override
    protected void pick(Entity npc, CompiledNpc program, CompoundTag data) {
        CompoundTag entityData = npc.saveWithoutId(new CompoundTag());
        entityData.putString("id", EntityType.getKey(npc.getType()).toString());
        SKIPPED_ENTITY_KEYS.forEach(entityData::remove);
        data.put(ENTITY_KEY, entityData);
        data.put(PROGRAM_KEY, program.save());
        if (program.info().hasHome) {
            BlockPos at = npc.blockPosition();
            data.putIntArray(HOME_OFFSET_KEY, new int[]{
                    program.info().homeX - at.getX(), program.info().homeY - at.getY(), program.info().homeZ - at.getZ()});
        }
    }

    @Override
    protected void place(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 feet, CompoundTag data, Component npcName) {
        if (!data.contains(ENTITY_KEY, Tag.TAG_COMPOUND) || !data.contains(PROGRAM_KEY, Tag.TAG_COMPOUND)) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.pick_npc_first"), true);
            return;
        }
        CompiledNpc program = CompiledNpc.load(data.getCompound(PROGRAM_KEY));
        if (!Authoring.allows(player, program)) {
            return;
        }
        float facePlayer = player.getYRot() + 180.0F;
        Optional<Entity> spawned = Optional.ofNullable(EntityType.loadEntityRecursive(data.getCompound(ENTITY_KEY), level, entity -> {
            entity.moveTo(feet.x, feet.y, feet.z, facePlayer, 0.0F);
            return entity;
        }));
        if (spawned.isEmpty()) {
            player.displayClientMessage(Component.translatable("item.npc_assembler.npc_wand.mode.copy.failed", npcName), true);
            return;
        }
        Entity copy = spawned.get();
        copy.setDeltaMovement(Vec3.ZERO);
        if (copy instanceof LivingEntity living) {
            living.setYHeadRot(facePlayer);
            living.setYBodyRot(facePlayer);
        }
        int[] homeOffset = data.getIntArray(HOME_OFFSET_KEY);
        if (homeOffset.length == 3) {
            program.info().setHome(pos.getX() + homeOffset[0], pos.getY() + homeOffset[1], pos.getZ() + homeOffset[2]);
        }
        NpcHolder.set(copy, program);
        NpcHolder.resetMemory(copy);
        level.addFreshEntity(copy);
        player.displayClientMessage(Component.translatable("item.npc_assembler.npc_wand.mode.copy.done", npcName), true);
    }
}
