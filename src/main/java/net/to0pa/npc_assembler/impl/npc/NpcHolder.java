package net.to0pa.npc_assembler.impl.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.attachment.Attachment;
import net.to0pa.npc_assembler.impl.attachment.Attachments;
import net.to0pa.npc_assembler.impl.server.MemoryStore;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

@ApiStatus.Internal
public final class NpcHolder {
    public static final Attachment<CompiledNpc> PROGRAM =
            Attachments.persistent(NpcAssembler.id("program"), CompiledNpc.CODEC);
    public static final Attachment<MemoryStore> MEMORY =
            Attachments.persistent(NpcAssembler.id("memory"), MemoryStore.CODEC);
    private static final Attachment<Vec3i> HOME_OFFSET =
            Attachments.persistent(NpcAssembler.id("home_offset"), Vec3i.CODEC);

    private NpcHolder() {}

    public static void init() {}

    public static Optional<CompiledNpc> get(Entity entity) {
        Optional<CompiledNpc> program = PROGRAM.get(entity);
        if (program.isPresent() && program.get().info().relative && program.get().info().hasHome) {
            // a relative home is saved as an offset, so copies of the entity keep it (see set):
            // resolve it against the entity's position once, then store the absolute home
            Optional<Vec3i> offset = HOME_OFFSET.get(entity);
            if (offset.isPresent()) {
                BlockPos pos = entity.blockPosition();
                program.get().info().setHome(pos.getX() + offset.get().getX(), pos.getY() + offset.get().getY(), pos.getZ() + offset.get().getZ());
                HOME_OFFSET.remove(entity);
                PROGRAM.set(entity, program.get());
            }
        }
        return program;
    }

    public static boolean isNpc(Entity entity) {
        return PROGRAM.get(entity).isPresent();
    }

    public static void set(Entity entity, @Nullable CompiledNpc program) {
        if (program == null) {
            PROGRAM.remove(entity);
            MEMORY.remove(entity);
            HOME_OFFSET.remove(entity);
            return;
        }
        PROGRAM.set(entity, program);
        if (program.info().relative && program.info().hasHome) {
            BlockPos pos = entity.blockPosition();
            HOME_OFFSET.set(entity, new Vec3i(
                    program.info().homeX - pos.getX(), program.info().homeY - pos.getY(), program.info().homeZ - pos.getZ()));
        } else {
            HOME_OFFSET.remove(entity);
        }
    }

    public static MemoryStore memory(Entity entity) {
        return MEMORY.getOrCreate(entity, MemoryStore::new);
    }

    public static void resetMemory(Entity entity) {
        MEMORY.remove(entity);
    }

    public static void setMemory(Entity entity, MemoryStore memory) {
        MEMORY.set(entity, memory);
    }
}
