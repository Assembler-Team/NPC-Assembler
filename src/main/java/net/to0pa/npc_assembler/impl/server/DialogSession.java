package net.to0pa.npc_assembler.impl.server;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.level.Level;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.block.ShortcutKey;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.compiler.ProgramCompiler;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.ProgramRun;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.AnswerView;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundCloseDialog;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundShowDialog;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundProgramError;
import com.macuguita.npcasm.Vm;
import com.macuguita.npcasm.VmError;
import com.macuguita.npcasm.host.LinkedModule;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.Optional;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.block.NpcInfo;

@ApiStatus.Internal
final class DialogSession {
    private final ServerPlayer player;
    private final CompiledNpc compiled;
    private final NpcInfo info;
    private final @Nullable Entity npc;
    // the narrator's id for a narrator's dialog (then npc is null), else null
    private @Nullable String narrator;
    private final boolean test;
    private final String entry;
    private final Level level;
    private ProgramRun<MinecraftHostContext> running;
    private NpcMerchant merchant;
    private final Map<String, Object> data = new HashMap<>();
    private final List<Runnable> endActions = new ArrayList<>();
    private final BlockContext context = new Context();
    private final MemoryStore testMemory = new MemoryStore();
    private int sequence;
    private boolean finished;

    DialogSession(ServerPlayer player, CompiledNpc compiled, @Nullable Entity npc, @Nullable String narrator, boolean test) {
        this(player, compiled, npc, narrator, test, ProgramCompiler.ENTRY);
    }

    // entry: the module's entry point to run, the main one or a Trigger block's
    DialogSession(ServerPlayer player, CompiledNpc compiled, @Nullable Entity npc, @Nullable String narrator, boolean test,
                  String entry) {
        this.entry = entry;
        this.player = player;
        this.compiled = compiled;
        this.info = compiled.info();
        this.npc = npc;
        this.narrator = narrator;
        this.test = test;
        this.level = player.level();
    }

    void renameNarrator(String oldId, String newId) {
        if (oldId.equals(narrator)) {
            narrator = newId;
        }
    }

    UUID playerId() {
        return player.getUUID();
    }

    @Nullable Entity npc() {
        return npc;
    }

    ServerPlayer player() {
        return player;
    }

    Level level() {
        return level;
    }

    boolean isTest() {
        return test;
    }

    long gameTime() {
        return level.getGameTime();
    }

    int cooldownTicks() {
        return info.cooldownSeconds * 20;
    }

    void begin() {
        LinkedModule<MinecraftHostContext> module;
        try {
            module = compiled.link();
        } catch (RuntimeException e) {
            fail(e.getMessage(), e);
            return;
        }
        running = new ProgramRun<>(module, new SessionHost(), DialogManager.BUDGET);
        // a Trigger block removed since: its entry point is gone, so the main one runs
        running.start(module.entry(entry).isPresent() ? entry : ProgramCompiler.ENTRY);
        endIfDone();
    }

    void choose(int clientSequence, int answer) {
        if (!finished && clientSequence == sequence && running != null && running.answer(answer)) {
            endIfDone();
        }
    }

    // Ends the dialog early when the NPC allows it and the client still shows the current dialog.
    void exit(int clientSequence) {
        if (!finished && clientSequence == sequence && info.allowExit) {
            end();
        }
    }

    void tick() {
        if (!finished && running != null) {
            running.tick();
            endIfDone();
        }
    }

    // ends the dialog once its program has. A command of the program may have ended it already (and even started
    // another one for this player, which must not be ended here).
    private void endIfDone() {
        if (finished) {
            return;
        }
        if (running.status() == Vm.Status.FAILED) {
            running.error().ifPresent(this::report);
            fail(running.error().map(VmError::toString).orElse("unknown error"), null);
        } else if (running.status() == Vm.Status.DONE) {
            end();
        }
    }

    // lets the editor point at the block: at once for a test, else when it is next opened
    private void report(VmError error) {
        compiled.blockAt(error.pc()).ifPresent(block -> {
            compiled.recordFailure(new CompiledNpc.Failure(block, error.message()));
            if (test && (npc != null || narrator != null)) {
                PacketDistributor.sendToPlayer(player, new ClientboundProgramError(npc != null ? npc.getId() : -1, block, error.message()));
            }
        });
    }

    private void fail(String reason, @Nullable RuntimeException cause) {
        String label = !info.name.isEmpty() ? info.name : narrator != null ? "narrator:" + narrator : "unnamed";
        NpcAssembler.LOGGER.error("NPC program of {} stopped: {}", label, reason, cause);
        // the author testing it should see why
        if (test) {
            player.sendSystemMessage(Component.translatable("npc_assembler.program.failed", reason));
        }
        end();
    }

    private void end() {
        DialogManager.end(player);
    }

    void finish() {
        if (finished) {
            return;
        }
        finishCommon();
        PacketDistributor.sendToPlayer(player, new ClientboundCloseDialog(false));
        DialogManager.onSessionFinished(this);
    }

    void finishSilently() {
        if (finished) {
            return;
        }
        finishCommon();
        DialogManager.onSessionFinished(this);
    }

    private void finishCommon() {
        finished = true;
        if (running != null) {
            running.kill();
        }
        if (merchant != null && merchant.getTradingPlayer() == player && player.containerMenu instanceof MerchantMenu) {
            player.closeContainer();
        }
        merchant = null;
        for (Runnable action : endActions) {
            try {
                action.run();
            } catch (RuntimeException e) {
                NpcAssembler.LOGGER.error("NPC program end action failed", e);
            }
        }
        endActions.clear();
    }

    private final class Context implements BlockContext {
        @Override
        public ServerPlayer player() {
            return player;
        }

        @Override
        public @Nullable Entity npc() {
            return npc;
        }

        @Override
        public ServerLevel level() {
            return EntityAccess.level(player);
        }

        private NpcProgram snapshot;

        @Override
        public NpcProgram program() {
            // the session never mutates the program mid-run, so one snapshot per dialog is enough
            if (snapshot == null) {
                snapshot = compiled.program().immutableSnapshot();
            }
            return snapshot;
        }

        @Override
        public boolean isTest() {
            return test;
        }

        @Override
        public boolean isFinished() {
            return finished;
        }

        @Override
        public String fill(String text) {
            String uuid = source().getStringUUID();
            return text.replace("${player}", player.getName().getString())
                    .replace("${self}", uuid)
                    .replace("${selfUuid}", uuid)
                    .replace("${selfName}", info.name);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T data(String key, Supplier<T> create) {
            Object value = data.get(key);
            if (value == null) {
                value = create.get();
                data.put(key, value);
            }
            return (T) value;
        }

        @Override
        public NpcMemory playerMemory() {
            MemoryStore store = store();
            return store.player(player.getUUID(), () -> save(store));
        }

        @Override
        public NpcMemory sharedMemory() {
            MemoryStore store = store();
            return store.shared(() -> save(store));
        }

        private MemoryStore store() {
            if (!test && narrator != null) {
                return Narrators.memory(EntityAccess.level(player).getServer(), narrator);
            }
            return test || npc == null ? testMemory : NpcHolder.memory(npc);
        }

        private void save(MemoryStore store) {
            if (!test && narrator != null) {
                Narrators.setMemory(EntityAccess.level(player).getServer(), narrator, store);
            } else if (!test && npc != null) {
                // the memory is an attachment: re-attach it so the change is saved
                NpcHolder.setMemory(npc, store);
            }
        }

        @Override
        public void onEnd(Runnable action) {
            if (finished) {
                action.run();
            } else {
                endActions.add(action);
            }
        }
    }

    // the dialog's side of the host functions
    private final class SessionHost extends MinecraftHostContext {
        SessionHost() {
            super(context);
        }

        @Override
        public void showDialog(List<String> pages, List<Answer> answers, boolean more) {
            sequence++;
            List<AnswerView> shown = new ArrayList<>();
            for (Answer answer : answers) {
                shown.add(new AnswerView(answer.text(), shortcut(answer.key())));
            }
            PacketDistributor.sendToPlayer(player, new ClientboundShowDialog(sequence, npc == null ? -1 : npc.getId(),
                    info, pages, shown, more));
        }

        private ShortcutKey shortcut(String name) {
            for (ShortcutKey key : ShortcutKey.values()) {
                if (key.getSerializedName().equals(name)) {
                    return key;
                }
            }
            return ShortcutKey.NONE;
        }

        @Override
        public void hideDialog(boolean keepFocus) {
            // focused: only the box is hidden, the player stays frozen and looking at the NPC
            PacketDistributor.sendToPlayer(player, new ClientboundCloseDialog(true, keepFocus));
        }

        @Override
        public Optional<BooleanSupplier> openTrades(List<Trade.Offer> offers) {
            AtomicBoolean closed = new AtomicBoolean();
            NpcMerchant trader = new NpcMerchant(offers, player.level().registryAccess(), () -> closed.set(true));
            if (!trader.hasOffers()) {
                return Optional.empty();
            }
            PacketDistributor.sendToPlayer(player, new ClientboundCloseDialog(true));
            merchant = trader;
            trader.setTradingPlayer(player);
            Component title;
            if (info.name.isBlank() && npc != null) {
                title = npc.getDisplayName();
            } else {
                title = Component.literal(info.name);
            }
            trader.openTradingScreen(player, title, 0);
            if (!(player.containerMenu instanceof MerchantMenu)) {
                merchant = null;
                return Optional.empty();
            }
            return Optional.of(() -> {
                if (!closed.get()) {
                    return false;
                }
                merchant = null;
                return true;
            });
        }

        @Override
        public void end() {
            DialogSession.this.end();
        }
    }
}
