package net.to0pa.npc_assembler.api.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.Goto;
import net.to0pa.npc_assembler.impl.block.GotoAppendix;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.util.Codecs;
import net.to0pa.npc_assembler.impl.util.ValueCodecs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A complete NPC: the base block's info, the script hanging under it, and loose stacks
 * the author left on the editor canvas (kept, but never run, except those headed by a Trigger block, which run when
 * their trigger fires, or by an Appendix start block, which run when an Execute appendix block says so).
 */
public final class NpcProgram {
    /**
     * The saved format version, written into every program so a future format change can be detected
     * (see {@link #read}).
     */
    public static final int FORMAT_VERSION = 1;

    public NpcInfo info = new NpcInfo();
    public List<Program> script = new ArrayList<>();
    public List<LooseStack> loose = new ArrayList<>();
    /**
     * Where the base block sits on the editor canvas.
     */
    public int baseX = 40;
    public int baseY = 30;

    public static NpcProgram createDefault() {
        NpcProgram program = new NpcProgram();
        program.script.add(Dialog.createDefault());
        return program;
    }

    /**
     * True when nothing was built yet: no blocks, or only the default hello dialog.
     */
    public boolean isBlankOrDefault() {
        if (!loose.isEmpty()) {
            return false;
        }
        if (script.isEmpty()) {
            return true;
        }
        Dialog fresh = Dialog.createDefault();
        return script.size() == 1 && script.get(0) instanceof Dialog dialog && dialog.answers.isEmpty()
                && dialog.pages.equals(fresh.pages);
    }

    public static final Codec<NpcProgram> CODEC = ValueCodecs.bridged(NpcProgram::write, NpcProgram::read);

    public void write(ValueOutput output) {
        output.putInt("format", FORMAT_VERSION);
        markLabels();
        output.store("info", NpcInfo.CODEC, info);
        Program.writeList(output, "script", script);
        if (!loose.isEmpty()) {
            ValueOutput.TypedOutputList<LooseStack> looseList = output.list("loose", LooseStack.CODEC);
            for (LooseStack stack : loose) {
                looseList.add(stack);
            }
        }
        if (baseX != 40 || baseY != 30) {
            output.store("base", Codecs.POS2_CODEC, new int[]{baseX, baseY});
        }
    }

    /**
     * Marks every block whose id must be saved: Skip to dialog and Execute appendix targets, and blocks with a use limit
     * (their counters are keyed on the id). Like labels in C, ids are only written when something uses them.
     */
    private void markLabels() {
        Set<String> targets = new HashSet<>();
        collectGotoTargets(script, targets);
        for (LooseStack stack : loose) {
            collectGotoTargets(stack.blocks, targets);
        }
        markLabels(script, targets);
        // Trigger blocks' stacks and appendices run too
        for (LooseStack stack : loose) {
            markLabels(stack.blocks, targets);
        }
    }

    private static void collectGotoTargets(List<Program> blocks, Set<String> targets) {
        for (Program block : blocks) {
            if (block instanceof Goto jump && !jump.target.isEmpty()) {
                targets.add(jump.target);
            } else if (block instanceof GotoAppendix jump && !jump.target.isEmpty()) {
                targets.add(jump.target);
            }
            for (int i = 0; i < block.savedBranchCount(); i++) {
                collectGotoTargets(block.branch(i), targets);
            }
        }
    }

    private static void markLabels(List<Program> blocks, Set<String> targets) {
        for (Program block : blocks) {
            block.label = targets.contains(block.id) || block.needsId();
            for (int i = 0; i < block.savedBranchCount(); i++) {
                markLabels(block.branch(i), targets);
            }
        }
    }

    public static NpcProgram read(ValueInput input) {
        int format = input.getIntOr("format", 0);
        if (format > FORMAT_VERSION) {
            NpcAssembler.LOGGER.warn("NPC program uses format version {} but this mod only knows {}; trying to read it anyway", format, FORMAT_VERSION);
        }
        NpcProgram program = new NpcProgram();
        program.info = input.read("info", NpcInfo.CODEC).orElseGet(NpcInfo::new);
        program.script = Program.readList(input, "script");
        for (LooseStack stack : input.listOrEmpty("loose", LooseStack.CODEC)) {
            program.loose.add(stack);
        }
        input.read("base", Codecs.POS2_CODEC).ifPresent(base -> {
            program.baseX = base[0];
            program.baseY = base[1];
        });
        return program;
    }

    public CompoundTag save() {
        return (CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, this).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
    }

    public static NpcProgram load(CompoundTag tag) {
        return CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
    }

    public NpcProgram copy() {
        return load(save());
    }

    /**
     * A detached snapshot of this program with read-only top-level block lists, for handing out as
     * the running program: nothing done to the snapshot can affect the original.
     */
    public NpcProgram immutableSnapshot() {
        NpcProgram snapshot = copy();
        snapshot.script = List.copyOf(snapshot.script);
        snapshot.loose = List.copyOf(snapshot.loose);
        return snapshot;
    }

    public String toJson() {
        JsonElement json = CODEC.encodeStart(JsonOps.INSTANCE, this).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
        return json.toString();
    }

    public static NpcProgram fromJson(String text) {
        return fromJson(JsonParser.parseString(text));
    }

    public static NpcProgram fromJson(JsonElement json) {
        // JSON loses number types. NpcInfo/blocks read with defaults so this stays safe.
        return CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow(() -> new IllegalArgumentException("Not an NPC program"));
    }

    /**
     * Visits every block, including blocks inside answers and loose stacks.
     */
    public void forEachBlock(Consumer<Program> visitor) {
        visit(script, visitor);
        for (LooseStack stack : loose) {
            visit(stack.blocks, visitor);
        }
    }

    private static void visit(List<Program> blocks, Consumer<Program> visitor) {
        for (Program block : blocks) {
            visitor.accept(block);
            for (int i = 0; i < block.savedBranchCount(); i++) {
                visit(block.branch(i), visitor);
            }
        }
    }

    public List<Dialog> dialogs() {
        List<Dialog> dialogs = new ArrayList<>();
        forEachBlock(block -> {
            if (block instanceof Dialog dialog) {
                dialogs.add(dialog);
            }
        });
        return dialogs;
    }

    public static final class LooseStack {
        public int x;
        public int y;
        public List<Program> blocks;

        public LooseStack(int x, int y, List<Program> blocks) {
            this.x = x;
            this.y = y;
            // the codec decodes to an immutable list. Keep a mutable copy so the editor can edit it
            this.blocks = new ArrayList<>(blocks);
        }

        static final Codec<LooseStack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codecs.POS2_CODEC.fieldOf("pos").forGetter(stack -> new int[]{stack.x, stack.y}),
                Program.CODEC.listOf().fieldOf("blocks").forGetter(stack -> stack.blocks)
        ).apply(instance, (pos, blocks) -> new LooseStack(pos[0], pos[1], blocks)));

    }
}
