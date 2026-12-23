package net.to0pa.npc_assembler.impl.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.block.NarratorRules;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.item.NpcWandItem;
import net.to0pa.npc_assembler.impl.item.WandMode;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSaveResult;
import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.impl.network.serverbound.*;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.util.Optional;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import org.jspecify.annotations.Nullable;

// Handles packets sent by clients, on the server thread.
@ApiStatus.Internal
public final class ServerPacketHandler {
    private static final double MAX_EDIT_DISTANCE_SQ = 64 * 64;
    private static final String SAVE_FAILED = "npc_assembler.message.save_failed";
    private static final String OUT_OF_REACH = "npc_assembler.message.out_of_reach";
    private static final String NO_PERMISSION = "npc_assembler.message.no_permission";

    private ServerPacketHandler() {}

    public static void program(ServerboundProgram packet, ServerPlayer player) {
        int targetId = packet.narrator().isEmpty() ? packet.entityId() : -1;
        if (!player.canUseGameMasterBlocks()) {
            report(player, targetId, NO_PERMISSION, "");
            return;
        }
        CompoundTag tag;
        try {
            tag = Packets.decompress(packet.data());
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Invalid NPC program from {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.translatable(SAVE_FAILED, String.valueOf(e.getMessage())));
            report(player, targetId, SAVE_FAILED, String.valueOf(e.getMessage()));
            return;
        }
        if (!packet.narrator().isEmpty()) {
            if (packet.test()) {
                testNarrator(player, packet.narrator(), tag);
            } else {
                saveNarrator(player, packet.narrator(), tag);
            }
        } else if (packet.test()) {
            testProgram(player, packet.entityId(), tag);
        } else {
            saveProgram(player, packet.entityId(), tag);
        }
    }

    private static void saveNarrator(ServerPlayer player, String id, CompoundTag tag) {
        prepareNarrator(player, tag).ifPresent(compiled -> {
            if (Narrators.set(EntityAccess.level(player).getServer(), id, compiled)) {
                player.displayClientMessage(Component.translatable("npc_assembler.message.saved"), true);
                PacketDistributor.sendToPlayer(player, ClientboundSaveResult.saved(-1));
            } else {
                report(player, -1, Narrators.MISSING_PROBLEM, "");
            }
        });
    }

    private static void testNarrator(ServerPlayer player, String id, CompoundTag tag) {
        prepareNarrator(player, tag).ifPresent(compiled -> DialogManager.startNarratorTest(player, compiled, id));
    }

    private static Optional<CompiledNpc> prepareNarrator(ServerPlayer player, CompoundTag tag) {
        return parse(tag, -1, player)
                .filter(program -> checkNarratorCompatible(program, player))
                .flatMap(program -> compile(program, null, -1, player))
                .filter(compiled -> checkAuthoring(compiled, -1, player));
    }

    private static boolean checkNarratorCompatible(NpcProgram program, ServerPlayer player) {
        Optional<Program> incompatible = NarratorRules.firstIncompatible(program);
        if (incompatible.isPresent()) {
            // the detail is the block's name key: the client translates it
            report(player, -1, NarratorRules.INCOMPATIBLE_PROBLEM, incompatible.get().kind().translationKey());
            return false;
        }
        return true;
    }

    // the Narrators screen: list, add, delete or edit a narrator
    public static void narrator(ServerboundNarrator packet, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable(NO_PERMISSION), true);
            return;
        }
        MinecraftServer server = EntityAccess.level(player).getServer();
        String id = packet.id().trim();
        switch (packet.action()) {
            case LIST -> DialogManager.openNarrators(player);
            case CREATE -> DialogManager.openNarrators(player, Narrators.create(server, id).orElse(""));
            case DELETE -> {
                Narrators.delete(server, id);
                DialogManager.openNarrators(player);
            }
            case EDIT -> DialogManager.openNarratorEditor(player, id);
            case RENAME -> DialogManager.openNarrators(player, Narrators.rename(server, id, packet.newId().trim()).orElse(""));
        }
    }

    // a change to the server-wide Bundle from an editor; every editor gets the new bundle
    public static void bundle(ServerboundBundle packet, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable(NO_PERMISSION), true);
            return;
        }
        MinecraftServer server = EntityAccess.level(player).getServer();
        boolean changed = switch (packet.action()) {
            case ADD -> Bundle.add(server, packet.entry());
            case REMOVE -> Bundle.remove(server, packet.entry());
            case RENAME -> Bundle.rename(server, packet.entry(), packet.name());
        };
        if (changed) {
            Bundle.syncAll(server);
        } else {
            Bundle.sync(player); // this editor's copy was out of date or the entry was rejected
        }
    }

    private static void saveProgram(ServerPlayer player, int entityId, CompoundTag tag) {
        Optional<Entity> npc = reachable(player, entityId);
        if (npc.isEmpty()) {
            return;
        }
        prepare(tag, npc.get(), player).ifPresent(compiled -> {
            NpcHolder.set(npc.get(), compiled);
            NpcBehavior.apply(npc.get(), compiled.info());
            player.displayClientMessage(Component.translatable("npc_assembler.message.saved"), true);
            PacketDistributor.sendToPlayer(player, ClientboundSaveResult.saved(entityId));
        });
    }

    private static void testProgram(ServerPlayer player, int entityId, CompoundTag tag) {
        Optional<Entity> npc = reachable(player, entityId);
        if (npc.isEmpty()) {
            return;
        }
        prepare(tag, npc.get(), player).ifPresent(compiled -> DialogManager.startTest(player, compiled, npc.get()));
    }

    // like editable, and the editor hears when the NPC cannot be changed
    private static Optional<Entity> reachable(ServerPlayer player, int entityId) {
        Optional<Entity> npc = editable(player, entityId);
        if (npc.isEmpty()) {
            player.sendSystemMessage(Component.translatable(OUT_OF_REACH));
            report(player, entityId, OUT_OF_REACH, "");
        }
        return npc;
    }

    // the editor's program ready to run, or nothing when it may not be: the player and their editor are told why
    private static Optional<CompiledNpc> prepare(CompoundTag tag, Entity npc, ServerPlayer player) {
        int entityId = npc.getId();
        return parse(tag, entityId, player)
                .flatMap(program -> compile(program, npc, entityId, player))
                .filter(compiled -> checkAuthoring(compiled, entityId, player));
    }

    private static boolean checkAuthoring(CompiledNpc compiled, int targetId, ServerPlayer player) {
        if (!Authoring.allows(player, compiled)) {
            report(player, targetId, "npc_assembler.message.privileged",
                    String.valueOf(NpcConfig.get().commandPermissionLevel));
            return false;
        }
        return true;
    }

    private static void report(ServerPlayer player, int entityId, String problem, String detail) {
        PacketDistributor.sendToPlayer(player, new ClientboundSaveResult(entityId, problem, detail));
    }

    public static void removeNpc(ServerboundRemoveNpc packet, ServerPlayer player) {
        Optional<Entity> npc = editable(player, packet.entityId());
        if (npc.isPresent() && NpcHolder.isNpc(npc.get())) {
            NpcHolder.get(npc.get()).ifPresent(program -> {
                NpcInfo info = program.info();
                NpcHolder.set(npc.get(), null);
                NpcBehavior.clear(npc.get(), info);
                player.displayClientMessage(Component.translatable("npc_assembler.message.removed"), true);
            });
        }
    }

    public static void chooseAnswer(ServerboundChooseAnswer packet, ServerPlayer player) {
        DialogManager.choose(player, packet.sequence(), packet.answer());
    }

    public static void exitDialog(ServerboundExitDialog packet, ServerPlayer player) {
        DialogManager.exit(player, packet.sequence());
    }

    public static void setWandMode(ServerboundSetWandMode packet, ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof NpcWandItem)) {
            return;
        }
        WandMode mode = packet.mode();
        if (mode != NpcWandItem.mode(held)) {
            NpcWandItem.setMode(held, mode);
        }
    }

    private static Optional<Entity> editable(ServerPlayer player, int entityId) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable(NO_PERMISSION), true);
            return Optional.empty();
        }
        Entity entity = player.level().getEntity(entityId);
        if (entity == null || entity instanceof Player || entity.distanceToSqr(player) > MAX_EDIT_DISTANCE_SQ) {
            return Optional.empty();
        }
        return Optional.of(entity);
    }

    // a program that cannot run is not saved, and its author is told why
    private static Optional<CompiledNpc> compile(NpcProgram program, @Nullable Entity npc, int targetId, ServerPlayer player) {
        // code that was not written with blocks shows as an empty editor: saving its settings keeps the code
        if (program.script.isEmpty() && program.loose.isEmpty() && npc != null) {
            Optional<CompiledNpc> kept = NpcHolder.get(npc).filter(current -> !current.hasBlocks());
            if (kept.isPresent()) {
                return Optional.of(kept.get().withInfo(program.info));
            }
        }
        try {
            return Optional.of(CompiledNpc.compile(program));
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not compile the NPC program from {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.translatable(SAVE_FAILED, String.valueOf(e.getMessage())));
            report(player, targetId, SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
    }

    private static Optional<NpcProgram> parse(CompoundTag tag, int targetId, ServerPlayer player) {
        try {
            return Optional.of(NpcProgram.load(tag));
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Invalid NPC program from {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.translatable(SAVE_FAILED, String.valueOf(e.getMessage())));
            report(player, targetId, SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
    }
}
