package net.to0pa.npc_assembler.impl.server;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import org.jetbrains.annotations.ApiStatus;

// Who may put a program on an NPC. Running a saved program takes no permission.
@ApiStatus.Internal
public final class Authoring {
    private Authoring() {}

    /**
     * Whether the player may save, test or copy this program. They are told when not.
     */
    public static boolean allows(ServerPlayer player, CompiledNpc npc) {
        int level = NpcConfig.get().commandPermissionLevel;
        if (player.hasPermissions(level) || !npc.isPrivileged()) {
            return true;
        }
        player.sendSystemMessage(Component.translatable("npc_assembler.message.privileged", level));
        return false;
    }
}
