package net.to0pa.npc_assembler.impl.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.to0pa.npc_assembler.impl.block.ChatTrigger;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Which of an NPC's triggers a click fires, and the proximity triggers: every few ticks, whether each player is
 * within the distance of the NPCs around them, so a chat starts when they come in (or go out).
 */
@ApiStatus.Internal
final class NpcTriggers {
    private static final int CHECK_EVERY_TICKS = 5;

    // by player: the NPC triggers they are within the distance of
    private static final Map<UUID, Set<Inside>> INSIDE = new HashMap<>();

    private record Inside(UUID npc, String entry) {}

    private NpcTriggers() {}

    /**
     * The entry point a right click starts: a sneak click trigger's when sneaking (if the NPC has one), else a right
     * click trigger's.
     */
    static Optional<String> forClick(CompiledNpc program, boolean sneaking) {
        List<CompiledNpc.Trigger> triggers = program.triggers();
        if (sneaking) {
            Optional<String> sneak = first(triggers, ChatTrigger.Type.SNEAK_CLICK);
            if (sneak.isPresent()) {
                return sneak;
            }
        }
        return first(triggers, ChatTrigger.Type.RIGHT_CLICK);
    }

    static Optional<String> forLeftClick(CompiledNpc program) {
        return first(program.triggers(), ChatTrigger.Type.LEFT_CLICK);
    }

    private static Optional<String> first(List<CompiledNpc.Trigger> triggers, ChatTrigger.Type type) {
        for (CompiledNpc.Trigger trigger : triggers) {
            if (trigger.trigger().type == type) {
                return Optional.of(trigger.entry());
            }
        }
        return Optional.empty();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_EVERY_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            check(player);
        }
    }

    private static void check(ServerPlayer player) {
        UUID playerId = player.getUUID();
        Set<Inside> before = INSIDE.getOrDefault(playerId, Set.of());
        if (player.isSpectator() || !player.isAlive()) {
            INSIDE.remove(playerId);
            return;
        }
        ServerLevel level = EntityAccess.level(player);
        Set<Inside> now = new HashSet<>();
        Set<UUID> seen = new HashSet<>();
        AABB around = player.getBoundingBox().inflate(ChatTrigger.MAX_DISTANCE + 1.0);
        for (Entity npc : level.getEntities(player, around, NpcHolder::isNpc)) {
            Optional<CompiledNpc> program = NpcHolder.get(npc);
            if (program.isEmpty()) {
                continue;
            }
            seen.add(npc.getUUID());
            double distanceSqr = player.distanceToSqr(npc);
            for (CompiledNpc.Trigger trigger : program.get().triggers()) {
                ChatTrigger settings = trigger.trigger();
                if (settings.type != ChatTrigger.Type.PROXIMITY) {
                    continue;
                }
                Inside key = new Inside(npc.getUUID(), trigger.entry());
                boolean in = distanceSqr <= settings.distance * settings.distance;
                boolean was = before.contains(key);
                if (in) {
                    now.add(key);
                }
                if (in != was && in != settings.onLeave) {
                    DialogManager.tryStart(player, npc, trigger.entry());
                }
            }
        }
        // NPCs that were near and are now out of the search box (or gone): left their distance
        for (Inside key : before) {
            if (seen.contains(key.npc())) {
                continue;
            }
            Entity npc = level.getEntity(key.npc());
            if (npc == null || npc.isRemoved()) {
                continue;
            }
            NpcHolder.get(npc).ifPresent(program -> {
                for (CompiledNpc.Trigger trigger : program.triggers()) {
                    if (trigger.entry().equals(key.entry()) && trigger.trigger().type == ChatTrigger.Type.PROXIMITY
                            && trigger.trigger().onLeave) {
                        DialogManager.tryStart(player, npc, trigger.entry());
                    }
                }
            });
        }
        if (now.isEmpty()) {
            INSIDE.remove(playerId);
        } else {
            INSIDE.put(playerId, now);
        }
    }

    static void forget(ServerPlayer player) {
        INSIDE.remove(player.getUUID());
    }

    static void clear() {
        INSIDE.clear();
    }
}
