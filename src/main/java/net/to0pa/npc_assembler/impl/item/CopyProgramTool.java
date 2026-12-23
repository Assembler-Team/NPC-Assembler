package net.to0pa.npc_assembler.impl.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.server.Authoring;
import net.to0pa.npc_assembler.impl.util.KeyText;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

// The Copy program mode of the wand: right-click an NPC to copy its blocks, then other entities to paste them.
// Only the program moves: the target keeps its own name, look, home and settings (or gets fresh ones if it was not an NPC yet).
@ApiStatus.Internal
public final class CopyProgramTool {
    private static final String KEY = "item.npc_assembler.npc_wand.mode.copy_program";
    private static final String PROGRAM_KEY = "program";

    private CopyProgramTool() {}

    public static Optional<CompoundTag> pick(ServerPlayer player, Entity source) {
        Optional<CompiledNpc> program = NpcHolder.get(source);
        if (program.isEmpty()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.not_npc"), true);
            return Optional.empty();
        }
        String name = nameOf(source, program.get().info());
        CompoundTag data = new CompoundTag();
        data.putString(NpcTool.NAME_KEY, name);
        data.put(PROGRAM_KEY, program.get().save());
        player.displayClientMessage(Component.translatable(KEY + ".picked", name, KeyText.icon("mouse_right")), true);
        return Optional.of(data);
    }

    public static void paste(ServerPlayer player, Entity target, CompoundTag data) {
        if (!NbtAccess.hasCompound(data, PROGRAM_KEY)) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.pick_npc_first", KeyText.icon("mouse_right")), true);
            return;
        }
        CompiledNpc copied = CompiledNpc.load(NbtAccess.compound(data, PROGRAM_KEY));
        if (!Authoring.allows(player, copied)) {
            return;
        }
        NpcInfo info = NpcHolder.get(target).map(npc -> npc.copy().info()).orElseGet(() -> fresh(target));
        // how Walk positions are read belongs with the blocks, so they keep working around the new home
        info.relative = copied.info().relative;
        if (!info.hasHome) {
            info.setHome(target.getBlockX(), target.getBlockY(), target.getBlockZ());
        }
        NpcHolder.set(target, copied.withInfo(info));
        // use counters are keyed on block ids, which came along with the copy
        NpcHolder.resetMemory(target);
        player.displayClientMessage(Component.translatable(KEY + ".done", NbtAccess.string(data, NpcTool.NAME_KEY), nameOf(target, info)), true);
    }

    // Info for an entity that was not an NPC yet, like the editor makes when it first opens one.
    private static NpcInfo fresh(Entity target) {
        NpcInfo info = new NpcInfo();
        info.name = target.getName().getString();
        return info;
    }

    private static String nameOf(Entity entity, NpcInfo info) {
        return info.name.isBlank() ? entity.getName().getString() : info.name;
    }
}
