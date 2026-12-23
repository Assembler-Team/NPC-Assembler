package net.to0pa.npc_assembler.impl.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.util.KeyText;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

// A pick-then-place wand mode (Move, Copy): right-click an NPC, then a block. The picked NPC is saved on the wand.
@ApiStatus.Internal
public abstract class NpcTool {
    public static final String NAME_KEY = "npc_name";

    protected abstract String translationKey();

    protected abstract void pick(Entity npc, CompiledNpc program, CompoundTag data);

    // Uses the tool with the picked NPC, so it stands in pos with its feet at feet (slabs, carpets, paths...).
    protected abstract void place(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 feet, CompoundTag data, Component npcName);

    public final Optional<CompoundTag> pickNpc(ServerPlayer player, Entity target) {
        Optional<CompiledNpc> program = NpcHolder.get(target);
        if (program.isEmpty()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.not_npc"), true);
            return Optional.empty();
        }
        CompoundTag data = new CompoundTag();
        String name = program.get().info().name.isBlank() ? target.getName().getString() : program.get().info().name;
        data.putString(NAME_KEY, name);
        pick(target, program.get(), data);
        player.displayClientMessage(Component.translatable(translationKey() + ".picked", name, KeyText.icon("mouse_right")), true);
        return Optional.of(data);
    }

    public final void use(ServerPlayer player, ServerLevel level, BlockPos pos, CompoundTag data) {
        place(player, level, pos, feet(level, pos), data, Component.literal(NbtAccess.string(data, NAME_KEY)));
    }

    // Where an entity standing in pos has its feet: on top of whatever it stands on.
    public static Vec3 feet(ServerLevel level, BlockPos pos) {
        Vec3 center = Vec3.atBottomCenterOf(pos);
        BlockPos below = pos.below();
        double belowTop = topOf(level, below).orElse(0.0) - 1.0;
        double inTop = topOf(level, pos).orElse(0.0);
        return new Vec3(center.x, pos.getY() + Math.max(belowTop, inTop), center.z);
    }

    // Height of the top of the block's collision shape at pos from its bottom. Empty when there is no collision.
    private static Optional<Double> topOf(ServerLevel level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? Optional.empty() : Optional.of(shape.max(Direction.Axis.Y));
    }
}
