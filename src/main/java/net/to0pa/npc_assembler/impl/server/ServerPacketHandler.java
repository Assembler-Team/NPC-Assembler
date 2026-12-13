package net.to0pa.npc_assembler.impl.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.util.Optional;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;

// Handles packets sent by clients, on the server thread.
@ApiStatus.Internal
public final class ServerPacketHandler {
    private static final double MAX_EDIT_DISTANCE_SQ = 64 * 64;
    private static final String SAVE_FAILED = "npc_assembler.message.save_failed";
    private static final String OUT_OF_REACH = "npc_assembler.message.out_of_reach";
    private static final String NO_PERMISSION = "npc_assembler.message.no_permission";

    private ServerPacketHandler() {}

    public static void program(ServerboundProgram packet, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            report(player, packet.entityId(), NO_PERMISSION, "");
            return;
        }
        CompoundTag tag;
        try {
            tag = Packets.decompress(packet.data());
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Invalid NPC program from {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.translatable(SAVE_FAILED, String.valueOf(e.getMessage())));
            report(player, packet.entityId(), SAVE_FAILED, String.valueOf(e.getMessage()));
            return;
        }
        if (!packet.narrator().isEmpty()) {
            narratorProgram(player, packet.narrator(), packet.test(), tag);
        } else if (packet.test()) {
            testProgram(player, packet.entityId(), tag);
        } else {
            saveProgram(player, packet.entityId(), tag);
        }
    }

    // a narrator's program: saved under its id, or tested (a dialog with no entity)
    private static void narratorProgram(ServerPlayer player, String id, boolean test, CompoundTag tag) {
        Optional<CompiledNpc> compiled = prepareNarrator(player, tag);
        if (compiled.isEmpty()) {
            return;
        }
        if (test) {
            DialogManager.startNarratorTest(player, compiled.get(), id);
        } else if (Narrators.set(player.server, id, compiled.get())) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.saved"), true);
            PacketDistributor.sendToPlayer(player, ClientboundSaveResult.saved(-1));
        } else {
            report(player, -1, "npc_assembler.narrators.missing", "");
        }
    }

    private static Optional<CompiledNpc> prepareNarrator(ServerPlayer player, CompoundTag tag) {
        NpcProgram program;
        try {
            program = NpcProgram.load(tag);
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Invalid narrator program from {}", player.getName().getString(), e);
            report(player, -1, SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
        Optional<Program> incompatible = NarratorRules.firstIncompatible(program);
        if (incompatible.isPresent()) {
            // the detail is the block's name key: the client translates it
            report(player, -1, NarratorRules.INCOMPATIBLE_PROBLEM, incompatible.get().kind().translationKey());
            return Optional.empty();
        }
        CompiledNpc compiled;
        try {
            compiled = CompiledNpc.compile(program);
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not compile the narrator program from {}", player.getName().getString(), e);
            report(player, -1, SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
        if (!Authoring.allows(player, compiled)) {
            report(player, -1, "npc_assembler.message.privileged", String.valueOf(NpcConfig.get().commandPermissionLevel));
            return Optional.empty();
        }
        return Optional.of(compiled);
    }

    // the Narrators screen: list, add, delete or edit a narrator
    public static void narrator(ServerboundNarrator packet, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable(NO_PERMISSION), true);
            return;
        }
        String id = packet.id().trim();
        switch (packet.action()) {
            case LIST -> DialogManager.openNarrators(player, "");
            case CREATE -> DialogManager.openNarrators(player, Narrators.create(player.server, id).orElse(""));
            case DELETE -> {
                Narrators.delete(player.server, id);
                DialogManager.openNarrators(player, "");
            }
            case EDIT -> DialogManager.openNarratorEditor(player, id);
            case RENAME -> DialogManager.openNarrators(player, Narrators.rename(player.server, id, packet.newId().trim()).orElse(""));
        }
    }

    // a change to the server-wide Bundle from an editor; every editor gets the new bundle
    public static void bundle(ServerboundBundle packet, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable(NO_PERMISSION), true);
            return;
        }
        boolean changed = switch (packet.action()) {
            case ADD -> Bundle.add(player.server, packet.entry());
            case REMOVE -> Bundle.remove(player.server, packet.entry());
            case REPLACE -> Bundle.replace(player.server, packet.entry(), packet.replacement());
        };
        if (changed) {
            Bundle.syncAll(player.server);
        } else {
            Bundle.sync(player); // this editor's copy was out of date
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
        Optional<CompiledNpc> compiled = parse(tag, npc, player).flatMap(program -> compile(program, npc, player));
        if (compiled.isPresent() && !Authoring.allows(player, compiled.get())) {
            report(player, npc.getId(), "npc_assembler.message.privileged",
                    String.valueOf(NpcConfig.get().commandPermissionLevel));
            return Optional.empty();
        }
        return compiled;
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
    private static Optional<CompiledNpc> compile(NpcProgram program, Entity npc, ServerPlayer player) {
        // code that was not written with blocks shows as an empty editor: saving its settings keeps the code
        if (program.script.isEmpty() && program.loose.isEmpty()) {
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
            report(player, npc.getId(), SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
    }

    private static Optional<NpcProgram> parse(CompoundTag tag, Entity npc, ServerPlayer player) {
        try {
            return Optional.of(NpcProgram.load(tag));
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Invalid NPC program from {}", player.getName().getString(), e);
            player.sendSystemMessage(Component.translatable(SAVE_FAILED, String.valueOf(e.getMessage())));
            report(player, npc.getId(), SAVE_FAILED, String.valueOf(e.getMessage()));
            return Optional.empty();
        }
    }
}
