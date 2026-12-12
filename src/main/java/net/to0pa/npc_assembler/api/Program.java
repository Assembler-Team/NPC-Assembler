package net.to0pa.npc_assembler.api;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.valueio.*;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.Unknown;
import net.to0pa.npc_assembler.impl.util.OpsValueInput;
import net.to0pa.npc_assembler.impl.util.OpsValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * One block of an NPC program. Blocks run top to bottom. See {@link Dialog} for branching.
 * <p>
 * Blocks are saved through {@link ValueOutput}/{@link ValueInput} (the backported vanilla API), with
 * {@link #CODEC} for list fields. To add a block type: extend this class, register a {@link BlockKind}
 * for it, and override {@link #run} (see ADDONS.md).
 */
public abstract class Program {
    /**
     * A block saved with {@link #save(ValueOutput)} / read back with {@link #load}, written straight into
     * the target {@link DynamicOps} (NBT, JSON, ...).
     */
    public static final Codec<Program> CODEC = Codec.of(new Encoder<>() {
        @Override
        public <T> DataResult<T> encode(Program block, DynamicOps<T> ops, T prefix) {
            OpsValueOutput<T> output = OpsValueOutput.create(ops);
            block.save(output);
            return DataResult.success(output.build());
        }
    }, new Decoder<>() {
        @Override
        public <T> DataResult<Pair<Program, T>> decode(DynamicOps<T> ops, T input) {
            Optional<OpsValueInput<T>> view = OpsValueInput.create(ops, input);
            if (view.isEmpty()) {
                return DataResult.error(() -> "Program block is not a compound");
            }
            Optional<Program> block = load(view.get(), view.get().rawTag().orElse(null));
            return block.<DataResult<Pair<Program, T>>>map(value -> DataResult.success(Pair.of(value, input)))
                    .orElseGet(() -> DataResult.error(() -> "Program block has no type"));
        }
    }, "Program");

    public String id;
    /**
     * True when the saved program must contain this block's {@link #id} because something points at it
     * (a Skip to dialog target, or the block's own use limit). Like a label in C: only written when used.
     * Set by {@link NpcProgram} before saving. Not serialized itself.
     */
    transient boolean label;
    /**
     * The settings turned external (by {@link ExternalSetting#key()}), each with the value block in its hole
     * (null while the hole is empty). Saved under {@code "external"} for every block type.
     */
    private final Map<String, @Nullable ValueBlock<?>> external = new HashMap<>();
    // the position x / y / z hole the value block being read is in (directly or through other value blocks)
    private static final ThreadLocal<@Nullable ExternalSetting<?>> POSITION_HOLE = new ThreadLocal<>();

    protected Program(String id) {
        this.id = id == null || id.isEmpty() ? newId() : id;
    }

    /**
     * True when the block's own settings key on its {@link #id} (a use limit stores its counters under it).
     */
    protected boolean needsId() {
        return false;
    }

    public abstract BlockKind kind();

    /**
     * True for blocks nothing can be attached under (Skip to dialog, End).
     */
    public boolean isCap() {
        return kind().cap;
    }

    /**
     * Number of outputs (C slots) the block has, each holding its own blocks. 0 for a normal block.
     * Blocks with outputs return {@link BlockResult#branch(int)} from {@link #run} to pick one.
     */
    public int branchCount() {
        return 0;
    }

    /**
     * Number of outputs saved with the block. Usually {@link #branchCount()}. A block that hides an
     * output depending on its settings returns all of them here, so the hidden blocks are kept.
     */
    protected int savedBranchCount() {
        return branchCount();
    }

    /**
     * The blocks inside output {@code index}.
     */
    public List<Program> branch(int index) {
        throw new IndexOutOfBoundsException(index);
    }

    /**
     * The name of output {@code index}, shown on its bar in the editor.
     */
    public Component branchLabel(int index) {
        return Component.literal(Integer.toString(index + 1));
    }

    /**
     * The key this output's blocks are saved under (default {@code "branch_<index>"}), so a block with
     * named outputs reads like a tagged union, e.g. {@code "if": [...], "else": [...]}.
     */
    public String branchKey(int index) {
        return "branch_" + index;
    }

    /**
     * Saves the outputs' blocks under their {@link #branchKey(int)}. Empty outputs are left out.
     */
    protected final void writeBranches(ValueOutput output) {
        for (int i = 0; i < savedBranchCount(); i++) {
            if (!branch(i).isEmpty()) {
                writeList(output, branchKey(i), branch(i));
            }
        }
    }

    protected final void readBranches(ValueInput input) {
        for (int i = 0; i < savedBranchCount(); i++) {
            for (Program block : input.listOrEmpty(branchKey(i), CODEC)) {
                branch(i).add(block);
            }
        }
    }

    /**
     * The settings of this block that can be turned external, in the order of their lines on the block.
     * None by default.
     */
    public List<ExternalSetting<?>> externalSettings() {
        return List.of();
    }

    /**
     * The value a setting has in the block's own settings (what the menu shows), or null when unknown. Used to
     * fill the hole with a value block when the setting is turned external.
     */
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        return null;
    }

    /**
     * Sets a setting's own value, from the value block in its hole when it is turned back (value is of the setting's type).
     */
    public void setOwnValue(ExternalSetting<?> setting, Object value) {}

    public final boolean isExternal(String key) {
        return external.containsKey(key);
    }

    /**
     * Turns a setting external (an empty hole) or back. Returns the value block that was in the hole, if any.
     */
    public final @Nullable ValueBlock<?> setExternal(String key, boolean value) {
        if (value) {
            if (!external.containsKey(key)) {
                external.put(key, null);
            }
            return null;
        }
        return external.remove(key);
    }

    /**
     * Moves a setting's external state (and the value block in its hole) to another key, e.g. when the
     * page it belongs to moves. The external state of {@code to} is replaced; {@code from} is left not external.
     */
    public final void moveExternal(String from, String to) {
        if (external.containsKey(from)) {
            external.put(to, external.remove(from));
        } else {
            external.remove(to);
        }
    }

    /**
     * The value block in the hole of an external setting, null when the hole is empty or the setting is not external.
     */
    public final @Nullable ValueBlock<?> input(String key) {
        return external.get(key);
    }

    /**
     * Puts a value block in the hole of a setting (null empties it). The setting becomes external.
     */
    public final void setInput(String key, @Nullable ValueBlock<?> value) {
        external.put(key, value);
    }

    /**
     * The output (see {@link #branch}) whose bar shows a setting's hole, or -1 (the default) to show it on a
     * line under the block's title. E.g. an answer's text is shown on that answer's bar.
     */
    public int externalBranch(ExternalSetting<?> setting) {
        return -1;
    }

    /**
     * The external settings shown under the block's title, in the order of {@link #externalSettings()}, grouped
     * by {@link ExternalSetting#line()}: one line each on the block.
     */
    public final List<List<ExternalSetting<?>>> externalLines() {
        return externalLines(-1);
    }

    /**
     * The external settings shown on the bar of output {@code branch} (-1: under the title), grouped by line.
     */
    public final List<List<ExternalSetting<?>>> externalLines(int branch) {
        if (external.isEmpty()) {
            return List.of();
        }
        Map<String, List<ExternalSetting<?>>> lines = new LinkedHashMap<>();
        for (ExternalSetting<?> setting : externalSettings()) {
            if (external.containsKey(setting.key()) && externalBranch(setting) == branch) {
                lines.computeIfAbsent(setting.line(), line -> new ArrayList<>()).add(setting);
            }
        }
        return List.copyOf(lines.values());
    }

    /**
     * True when any setting is external (wherever its hole is shown).
     */
    public final boolean hasExternal() {
        return !external.isEmpty();
    }

    /**
     * The value of a setting while the block runs: the value block's in its hole when the setting is
     * external and the hole holds a block of the right type, else {@code own} (the value set in the menu).
     */
    @SuppressWarnings("unchecked")
    public final <T> T valueOf(ExternalSetting<T> setting, T own, @Nullable BlockContext context) {
        ValueBlock<?> value = external.get(setting.key());
        if (value != null && value.valueType() == setting.type()) {
            // a value block in a hole of a value block that is itself in a position's x / y / z hole is read as in
            // that position hole (e.g. Entity position on Auto inside a Calculation in Walk's x)
            ExternalSetting<?> outer = POSITION_HOLE.get();
            ExternalSetting<?> hole = setting.axis() == null && this instanceof ValueBlock<?> && outer != null ? outer : setting;
            POSITION_HOLE.set(hole.axis() != null ? hole : null);
            T result;
            try {
                result = ((ValueBlock<T>) value).value(context, hole);
            } finally {
                POSITION_HOLE.set(outer);
            }
            if (result != null) {
                return result;
            }
        }
        return own;
    }

    /**
     * Gives {@code copy} this block's external settings, with copies of the value blocks in their holes.
     * Call it from {@link #copy()}; {@link #copyList} and {@link #duplicate()} also do it for every block.
     */
    protected final <P extends Program> P copyExternals(P copy) {
        copyExternals(this, copy);
        return copy;
    }

    private static void copyExternals(Program from, Program to) {
        to.external.clear();
        for (Map.Entry<String, @Nullable ValueBlock<?>> entry : from.external.entrySet()) {
            ValueBlock<?> value = entry.getValue();
            to.external.put(entry.getKey(), value == null ? null : value.copy());
        }
    }

    private void writeExternal(ValueOutput output) {
        if (external.isEmpty()) {
            return;
        }
        ValueOutput all = output.child("external");
        for (Map.Entry<String, @Nullable ValueBlock<?>> entry : external.entrySet()) {
            ValueOutput setting = all.child(entry.getKey());
            if (entry.getValue() != null) {
                setting.store("value", CODEC, entry.getValue());
            }
        }
    }

    private void readExternal(ValueInput input) {
        Optional<ValueInput> all = input.child("external");
        if (all.isEmpty()) {
            return;
        }
        for (ExternalSetting<?> setting : externalSettings()) {
            all.get().child(setting.key()).ifPresent(saved -> {
                Program value = saved.read("value", CODEC).orElse(null);
                external.put(setting.key(), value instanceof ValueBlock<?> block && block.valueType() == setting.type() ? block : null);
            });
        }
    }

    /**
     * Saves the block's settings ({@code type} and {@code id} are written for you).
     */
    protected abstract void write(ValueOutput output);

    /**
     * Runs the block on the server when the program reaches it. The default does nothing and goes
     * on with the next block.
     */
    public BlockResult run(BlockContext context) {
        return BlockResult.next();
    }

    public abstract Program copy();

    /**
     * A copy with new ids (for this block and every block inside it), so it can sit next to the original.
     */
    public Program duplicate() {
        Program copy = copy();
        copyExternals(this, copy);
        copy.renewIds();
        return copy;
    }

    private void renewIds() {
        id = newId();
        for (int i = 0; i < savedBranchCount(); i++) {
            for (Program block : branch(i)) {
                block.renewIds();
            }
        }
    }

    public final void save(ValueOutput output) {
        output.putString("type", kind().key());
        if (label) {
            output.putString("id", id);
        }
        write(output);
        writeExternal(output);
    }

    public final CompoundTag save() {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        save(output);
        return output.buildResult();
    }

    /**
     * Reads a saved block, empty when it has no type. A block of a type that is not registered is kept
     * as an {@link Unknown}.
     */
    public static Optional<Program> load(CompoundTag tag) {
        return load(TagValueInput.create(ProblemReporter.DISCARDING, HolderLookup.Provider.create(Stream.empty()), tag), tag);
    }

    /**
     * Reads a saved block from a {@link ValueInput}, empty when it has no type (unknown block types keep
     * no raw data on this path).
     */
    public static Optional<Program> load(ValueInput input) {
        return load(input, null);
    }

    private static Optional<Program> load(ValueInput input, @Nullable CompoundTag rawTag) {
        String type = input.getStringOr("type", "");
        String id = input.getStringOr("id", "");
        BlockKind kind = BlockKind.byKey(type);
        if (kind == null) {
            return type.isEmpty() ? Optional.empty() : Optional.of(new Unknown(id, type, rawTag != null ? rawTag : new CompoundTag()));
        }
        try {
            Program block = kind.read(id, input);
            if (block == null) {
                block = new Unknown(id, type, rawTag != null ? rawTag : new CompoundTag());
            } else {
                block.readExternal(input);
            }
            return Optional.of(block);
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read NPC program block of type {}", type, e);
            return Optional.of(new Unknown(id, type, rawTag != null ? rawTag : new CompoundTag()));
        }
    }

    public static Program create(BlockKind kind) {
        return kind.create();
    }

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public static void writeList(ValueOutput output, String key, List<Program> blocks) {
        ValueOutput.TypedOutputList<Program> list = output.list(key, CODEC);
        for (Program block : blocks) {
            list.add(block);
        }
    }

    public static List<Program> readList(ValueInput input, String key) {
        List<Program> blocks = new ArrayList<>();
        for (Program block : input.listOrEmpty(key, CODEC)) {
            blocks.add(block);
        }
        return blocks;
    }

    public static List<Program> copyList(List<Program> blocks) {
        List<Program> copy = new ArrayList<>();
        for (Program block : blocks) {
            Program blockCopy = block.copy();
            copyExternals(block, blockCopy);
            copy.add(blockCopy);
        }
        return copy;
    }

    protected static void writeStrings(ValueOutput output, String key, List<String> values) {
        ValueOutput.TypedOutputList<String> list = output.list(key, Codec.STRING);
        for (String value : values) {
            list.add(value);
        }
    }

    protected static List<String> readStrings(ValueInput input, String key) {
        List<String> values = new ArrayList<>();
        for (String value : input.listOrEmpty(key, Codec.STRING)) {
            values.add(value);
        }
        return values;
    }
}
