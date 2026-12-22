package net.to0pa.npc_assembler.impl.compiler;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.ProgramRun;
import net.to0pa.npc_assembler.impl.server.MemoryStore;
import com.macuguita.npcasm.BytecodeModule;
import com.macuguita.npcasm.Vm;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostRegistry;
import com.macuguita.npcasm.host.LinkedModule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A dialog without a game: it writes down what the program asked of it. The player carries {@link #carried} items.
 */
final class FakeSession extends MinecraftHostContext {
    final List<String> log;
    private static final UUID PLAYER_ID = new UUID(0, 1);

    final MemoryStore memory = new MemoryStore();
    int carried;
    ProgramRun<MinecraftHostContext> run;

    FakeSession() {
        this(new Context());
    }

    private FakeSession(Context context) {
        super(context);
        this.log = context.log;
        context.session = this;
    }

    FakeSession start(NpcProgram program) {
        return start(ProgramCompiler.compile(program), MinecraftHost.registry());
    }

    FakeSession start(BytecodeModule module, HostRegistry<MinecraftHostContext> host) {
        return start(module, host, ProgramCompiler.ENTRY);
    }

    // entry: the main entry point or a Trigger block's
    FakeSession start(NpcProgram program, String entry) {
        return start(ProgramCompiler.compile(program), MinecraftHost.registry(), entry);
    }

    FakeSession start(BytecodeModule module, HostRegistry<MinecraftHostContext> host, String entry) {
        run = new ProgramRun<>(LinkedModule.link(module, host, Effect.PRIVILEGED, NpcConfig.get().vmLimits()), this);
        run.start(entry);
        return this;
    }

    void answer(int answer) {
        run.answer(answer);
    }

    Vm.Status status() {
        if (run.status() == Vm.Status.FAILED) {
            throw new AssertionError(run.error().orElse(null));
        }
        return run.status();
    }

    @Override
    public void showDialog(List<String> pages, List<Answer> answers, boolean more) {
        log.add("dialog " + String.join("|", pages)
                + (answers.isEmpty() ? "" : " " + answers.stream().map(Answer::text).toList())
                + (more ? " more" : ""));
    }

    @Override
    public void hideDialog(boolean keepFocus) {
        log.add("hide");
    }

    @Override
    public Optional<BooleanSupplier> openTrades(List<Trade.Offer> offers) {
        log.add("trade " + offers.size());
        return Optional.empty();
    }

    @Override
    public void end() {
        run.kill();
    }

    @Override
    public String formatText(String text, Map<String, String> variables) {
        String filled = text.replace("${player}", "Alex");
        for (Map.Entry<String, String> variable : variables.entrySet()) {
            filled = filled.replace("${" + variable.getKey() + "}", variable.getValue());
        }
        return filled;
    }

    @Override
    public String itemName(ItemHandle item) {
        return "Emerald";
    }

    @Override
    public int countItems(ItemHandle item) {
        return carried;
    }

    @Override
    public boolean giveItems(ItemHandle item, int count) {
        log.add("give " + count);
        carried += count;
        return true;
    }

    @Override
    public boolean takeItems(ItemHandle item, int count) {
        if (carried < count) {
            return false;
        }
        log.add("take " + count);
        carried -= count;
        return true;
    }

    @Override
    public void showItemPopup(PopupKind kind, ItemHandle item, int count) {
        log.add("popup " + kind + " " + count);
    }

    // what addon blocks see; there is no player, NPC or world
    private static final class Context implements BlockContext {
        private final List<String> log = new ArrayList<>();
        private final Map<String, Object> data = new HashMap<>();
        private FakeSession session;

        @Override
        public ServerPlayer player() {
            return null;
        }

        @Override
        public Entity npc() {
            return null;
        }

        @Override
        public ServerLevel level() {
            return null;
        }

        @Override
        public NpcProgram program() {
            return new NpcProgram();
        }

        @Override
        public boolean isTest() {
            return false;
        }

        @Override
        public boolean isFinished() {
            return false;
        }

        @Override
        public String fill(String text) {
            return text.replace("${player}", "Alex");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T data(String key, Supplier<T> create) {
            return (T) data.computeIfAbsent(key, added -> create.get());
        }

        @Override
        public NpcMemory playerMemory() {
            return session.memory.player(PLAYER_ID, () -> {});
        }

        @Override
        public NpcMemory sharedMemory() {
            return session.memory.shared(() -> {});
        }

        @Override
        public void onEnd(Runnable action) {}
    }
}
