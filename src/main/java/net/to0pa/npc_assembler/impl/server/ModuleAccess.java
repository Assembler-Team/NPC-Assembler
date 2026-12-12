package net.to0pa.npc_assembler.impl.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.host.HostApi;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.impl.vm.asm.Assembler;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

// What api.NpcModules does.
@ApiStatus.Internal
public final class ModuleAccess {
    private ModuleAccess() {}

    public static void install(Entity npc, BytecodeModule module) {
        if (npc instanceof Player) {
            throw new IllegalArgumentException("A player cannot be an NPC");
        }
        NpcInfo info = NpcHolder.get(npc).map(CompiledNpc::info).orElseGet(NpcInfo::new);
        CompiledNpc compiled = CompiledNpc.fromModule(info, module);
        NpcHolder.set(npc, compiled);
        NpcBehavior.apply(npc, compiled.info());
    }

    public static boolean mayInstall(ServerPlayer player, BytecodeModule module) {
        return player.canUseGameMasterBlocks()
                && Authoring.allows(player, CompiledNpc.fromModule(new NpcInfo(), module));
    }

    public static Optional<BytecodeModule> of(Entity npc) {
        return NpcHolder.get(npc).map(CompiledNpc::module);
    }

    public static String hostApi() {
        return HostApi.json(MinecraftHost.registry());
    }

    public static BytecodeModule assemble(String text) {
        return Assembler.assemble(text);
    }
}
