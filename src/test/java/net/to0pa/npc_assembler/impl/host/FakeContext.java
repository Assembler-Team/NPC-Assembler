package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.server.MemoryStore;
import net.to0pa.npc_assembler.impl.vm.HostObject;
import net.to0pa.npc_assembler.impl.vm.asm.Assembler;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.LinkedModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * A session without a game: it writes down what the library asked of it.
 */
final class FakeContext implements HostContext {
    record Item(String id, int count) implements ItemHandle {}

    record Entity(String name) implements HostObject {
        @Override
        public String kind() {
            return BuiltinHost.ENTITY;
        }
    }

    // the payload of an item constant is kept as the id, the amount is read from it
    static final HostRegistry<FakeContext> REGISTRY = BuiltinHost.registry(payload ->
            new Item(payload, Integer.parseInt(payload.replaceAll("\\D", ""))));

    final List<String> log = new ArrayList<>();
    private static final UUID PLAYER_ID = new UUID(0, 1);

    final MemoryStore memory = new MemoryStore();
    int carried;

    static ProgramRun<FakeContext> run(String source, FakeContext context) {
        LinkedModule<FakeContext> module = LinkedModule.link(Assembler.assemble(source), REGISTRY,
                Effect.WRITE, NpcConfig.get().vmLimits());
        return new ProgramRun<>(module, context);
    }

    @Override
    public HostObject player() {
        return new Entity("Alex");
    }

    @Override
    public HostObject self() {
        return null;
    }

    @Override
    public String formatText(String text, java.util.Map<String, String> variables) {
        String filled = fill(text);
        for (java.util.Map.Entry<String, String> variable : variables.entrySet()) {
            filled = filled.replace("${" + variable.getKey() + "}", variable.getValue());
        }
        return filled;
    }

    @Override
    public String fill(String text) {
        return text.replace("${player}", "Alex");
    }

    @Override
    public RandomGenerator random() {
        return new Random(1);
    }

    @Override
    public NpcMemory playerMemory() {
        return memory.player(PLAYER_ID, () -> {});
    }

    @Override
    public NpcMemory sharedMemory() {
        return memory.shared(() -> {});
    }

    @Override
    public ItemHandle item(String id, int count) {
        return new Item(id, count);
    }

    @Override
    public String itemName(ItemHandle item) {
        return ((Item) item).id();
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
        carried -= count;
        return true;
    }

    @Override
    public void showItemPopup(PopupKind kind, ItemHandle item, int count) {
        log.add("popup " + kind + " " + count);
    }

    @Override
    public void showDialog(List<String> pages, List<Answer> answers, boolean more) {
        log.add("dialog " + pages + " " + answers.stream().map(Answer::text).toList());
    }

    @Override
    public void hideDialog(boolean keepFocus) {
        log.add("hide " + keepFocus);
    }
}
