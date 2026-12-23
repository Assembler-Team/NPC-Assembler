package net.to0pa.npc_assembler.impl.server;

import net.to0pa.npc_assembler.impl.config.NpcConfig;
import com.macuguita.npcasm.TickBudget;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundProgramError;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.Unknown;
import net.to0pa.npc_assembler.impl.item.NpcWandItem;
import net.to0pa.npc_assembler.impl.network.LargePayloads;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundNarratorList;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundOpenEditor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSyncSoundPacks;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSyncThemes;
import net.to0pa.npc_assembler.impl.npc.MannequinSettings;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.theme.Themes;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.*;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.block.NpcInfo;

// One dialog session per player. In memory only, ends on logout, death, dimension change or server stop.
@ApiStatus.Internal
public final class DialogManager {
    public static final int CHAT_COOLDOWN_TICKS = 20;

    private static final Map<UUID, DialogSession> SESSIONS = new HashMap<>();
    private static final Map<Entity, ServerPlayer> TALKING = new IdentityHashMap<>();
    private static final Map<UUID, Map<UUID, Long>> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> CHAT_COOLDOWNS = new HashMap<>();

    private DialogManager() {}

    // Called by every loader on entity right-click, both sides. True when the click was handled.
    public static boolean onInteractEntity(Player player, Level level, InteractionHand hand, Entity target) {
        if (player.isSpectator() || target instanceof Player) {
            return false;
        }
        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof NpcWandItem) {
            // the server checks the player may use the wand, and for Move / Copy that the clicked entity is an NPC
            if (hand == InteractionHand.MAIN_HAND && !level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                switch (NpcWandItem.mode(held)) {
                    case EDIT -> openEditor(serverPlayer, target);
                    case MOVE, COPY -> NpcWandItem.pickNpc(serverPlayer, held, target);
                    case COPY_PROGRAM -> NpcWandItem.copyProgram(serverPlayer, held, target);
                    case REMOVE -> removeEntity(serverPlayer, target);
                    case NARRATORS -> openNarrators(serverPlayer);
                }
            }
            return true;
        }
        // The client does not know which entities are NPCs. The server decides.
        if (level.isClientSide() || !NpcHolder.isNpc(target)) {
            return false;
        }
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer) {
            NpcHolder.get(target).flatMap(program -> NpcTriggers.forClick(program, player.isShiftKeyDown()))
                    .ifPresent(entry -> tryStart(serverPlayer, target, entry));
        }
        return true; // also block the off hand, so the NPC never gets its normal interaction
    }

    // Called by every loader when a player hits an entity, both sides. True when the hit started a chat (or would
    // have, but the player is busy): the NPC is then not hurt. NPCs without a left click trigger are hit as usual.
    public static boolean onAttackEntity(Player player, Level level, Entity target) {
        if (level.isClientSide() || player.isSpectator() || target instanceof Player || !(player instanceof ServerPlayer serverPlayer)
                || player.getMainHandItem().getItem() instanceof NpcWandItem) {
            return false;
        }
        Optional<String> entry = NpcHolder.get(target).flatMap(NpcTriggers::forLeftClick);
        entry.ifPresent(found -> tryStart(serverPlayer, target, found));
        return entry.isPresent();
    }

    private static void removeEntity(ServerPlayer player, Entity target) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        Component name = target.getName();
        // discard() removes the entity outright, so it works even on invulnerable NPCs
        target.discard();
        player.displayClientMessage(Component.translatable("npc_assembler.message.entity_removed", name), true);
    }

    private static void openEditor(ServerPlayer player, Entity target) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        CompiledNpc opened = NpcHolder.get(target)
                .map(CompiledNpc::copy)
                .orElseGet(() -> created(target));
        NpcInfo info = opened.info();
        if (!info.hasHome) {
            // where it stands now, until changed in the editor
            info.setHome(target.getBlockX(), target.getBlockY(), target.getBlockZ());
        }
        if (!info.hasEquipment && target instanceof LivingEntity living) {
            // what it wears now, until changed in the editor
            info.equipment = Equipment.of(living);
            info.hasEquipment = true;
        }
        if (!info.hasMannequin && target instanceof Mannequin mannequin) {
            // its skin and pose now, until changed in the editor
            MannequinSettings.fill(mannequin, info);
        }
        sendEditor(player, target.getId(), "", opened);
        NpcHolder.get(target).flatMap(CompiledNpc::lastFailure).ifPresent(failure -> PacketDistributor.sendToPlayer(player,
                new ClientboundProgramError(target.getId(), failure.block(), failure.message())));
    }

    public static void openNarrators(ServerPlayer player) {
        openNarrators(player, "");
    }

    // The Narrators screen (the NPC Wand's Narrators mode): the list of narrators. The problem is why the last
    // Add failed (a translation key), or empty.
    public static void openNarrators(ServerPlayer player, String problem) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, new ClientboundNarratorList(Narrators.ids(EntityAccess.level(player).getServer()), problem));
    }

    static void openNarratorEditor(ServerPlayer player, String id) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        Optional<CompiledNpc> narrator = Narrators.get(EntityAccess.level(player).getServer(), id);
        if (narrator.isEmpty()) {
            openNarrators(player, Narrators.MISSING_PROBLEM);
            return;
        }
        sendEditor(player, -1, id, narrator.get());
    }

    private static void sendEditor(ServerPlayer player, int entityId, String narrator, CompiledNpc compiled) {
        Set<String> unknownOnServer = new TreeSet<>();
        compiled.program().forEachBlock(block -> {
            if (block instanceof Unknown unknown) {
                unknownOnServer.add(unknown.type());
            }
        });
        PacketDistributor.sendToPlayer(player, new ClientboundSyncSoundPacks(SoundPacks.all()));
        PacketDistributor.sendToPlayer(player, new ClientboundSyncThemes(Themes.all()));
        Bundle.sync(player);
        PacketDistributor.sendToPlayer(player, new ClientboundOpenEditor(entityId, narrator, compiled,
                NpcTemplates.list(), List.copyOf(unknownOnServer)));
    }

    // Starts a narrator's dialog for the player using an already loaded narrator.
    static void startNarrator(ServerPlayer player, String id, CompiledNpc narrator) {
        begin(player, new DialogSession(player, narrator.copy(), null, id, false));
    }

    static void startNarratorTest(ServerPlayer player, CompiledNpc program, String id) {
        begin(player, new DialogSession(player, program.copy(), null, id, true));
    }

    static void onNarratorRenamed(String oldId, String newId) {
        for (DialogSession session : SESSIONS.values()) {
            session.renameNarrator(oldId, newId);
        }
    }

    // an entity that is not an NPC yet starts with a hello dialog
    private static CompiledNpc created(Entity target) {
        NpcProgram program = NpcProgram.createDefault();
        program.info.name = target.getName().getString();
        return CompiledNpc.compile(program);
    }

    // entry: the entry point of the trigger that fired (see NpcTriggers)
    static void tryStart(ServerPlayer player, Entity npc, String entry) {
        if (SESSIONS.containsKey(player.getUUID())) {
            return;
        }
        long now = player.level().getGameTime();
        if (now < CHAT_COOLDOWNS.getOrDefault(player.getUUID(), 0L)) {
            return;
        }
        Long readyAt = COOLDOWNS.getOrDefault(player.getUUID(), Map.of()).get(npc.getUUID());
        if (readyAt != null && now < readyAt) {
            return;
        }
        NpcHolder.get(npc).ifPresent(program -> begin(player, new DialogSession(player, program.copy(), npc, null, false, entry)));
    }

    static void start(ServerPlayer player, CompiledNpc program, Entity npc) {
        begin(player, new DialogSession(player, program.copy(), npc, null, false));
    }

    static void startTest(ServerPlayer player, CompiledNpc program, Entity npc) {
        begin(player, new DialogSession(player, program.copy(), npc, null, true));
    }

    private static void begin(ServerPlayer player, DialogSession session) {
        endSilently(player);
        PacketDistributor.sendToPlayer(player, new ClientboundSyncSoundPacks(SoundPacks.all()));
        PacketDistributor.sendToPlayer(player, new ClientboundSyncThemes(Themes.all()));
        SESSIONS.put(player.getUUID(), session);
        if (session.npc() != null) {
            TALKING.put(session.npc(), player);
        }
        session.begin();
    }

    static boolean startWith(ServerPlayer player, Entity npc) {
        Optional<CompiledNpc> program = NpcHolder.get(npc);
        if (program.isEmpty()) {
            return false;
        }
        start(player, program.get(), npc);
        return true;
    }

    public static void choose(ServerPlayer player, int sequence, int answer) {
        DialogSession session = SESSIONS.get(player.getUUID());
        if (session != null) {
            session.choose(sequence, answer);
        }
    }

    public static void exit(ServerPlayer player, int sequence) {
        DialogSession session = SESSIONS.get(player.getUUID());
        if (session != null) {
            session.exit(sequence);
        }
    }

    public static Optional<Player> talkingTo(LivingEntity npc) {
        return TALKING.isEmpty() ? Optional.empty() : Optional.ofNullable(TALKING.get(npc));
    }

    public static void end(ServerPlayer player) {
        DialogSession session = SESSIONS.remove(player.getUUID());
        if (session != null) {
            session.finish();
        }
    }

    public static void endSilently(ServerPlayer player) {
        DialogSession session = SESSIONS.remove(player.getUUID());
        if (session != null) {
            session.finishSilently();
        }
    }

    static void onSessionFinished(DialogSession session) {
        SESSIONS.remove(session.playerId(), session);
        if (session.npc() != null && TALKING.remove(session.npc(), session.player())) {
            // another player may still be talking to the same NPC
            for (DialogSession other : SESSIONS.values()) {
                if (other.npc() == session.npc()) {
                    TALKING.put(other.npc(), other.player());
                    break;
                }
            }
        }
        if (session.isTest()) {
            return;
        }
        CHAT_COOLDOWNS.put(session.playerId(), session.gameTime() + CHAT_COOLDOWN_TICKS);
        if (session.npc() != null && session.cooldownTicks() > 0) {
            COOLDOWNS.computeIfAbsent(session.playerId(), value -> new HashMap<>())
                    .put(session.npc().getUUID(), session.gameTime() + session.cooldownTicks());
        }
    }

    // shared by every dialog, refilled each tick
    static final TickBudget BUDGET = new TickBudget(Integer.MAX_VALUE);

    public static void tick(MinecraftServer server) {
        BUDGET.refill(NpcConfig.get().vm.fuelPerTick);
        NpcWalks.tick(server);
        NpcTriggers.tick(server);
        WorldRestores.tick();
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (DialogSession session : SESSIONS.values().toArray(new DialogSession[0])) {
            ServerPlayer player = server.getPlayerList().getPlayer(session.playerId());
            if (player == null) {
                SESSIONS.remove(session.playerId());
                session.finishSilently();
            } else if (!player.isAlive() || player.level() != session.level()
                    || (session.npc() != null && session.npc().isRemoved())) {
                end(player);
            } else {
                session.tick();
            }
        }
    }

    public static void onLogout(ServerPlayer player) {
        LargePayloads.forget(player);
        endSilently(player); // also walks the NPC back when its Walk to block asked for it
        NpcTriggers.forget(player);
        COOLDOWNS.remove(player.getUUID());
        CHAT_COOLDOWNS.remove(player.getUUID());
    }

    public static void clear() {
        Narrators.clear();
        NpcWalks.clear();
        NpcTriggers.clear();
        WorldRestores.clear();
        SESSIONS.clear();
        TALKING.clear();
        LargePayloads.clearServerParts();
        COOLDOWNS.clear();
        CHAT_COOLDOWNS.clear();
    }
}
