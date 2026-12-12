package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.BlockOutput;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// Checks the NPC's or player's NBT data at a path, like /execute if data. Continues in "true"/"false".
@ApiStatus.Internal
public final class DataCondition extends Program {
    public enum Output implements BlockOutput {
        TRUE, FALSE;

        @Override
        public int index() {
            return ordinal();
        }
    }

    private static final String[] LABELS = {"condition_true", "condition_false"};
    private static final String[] KEYS = {"if", "else"};

    public enum Target implements StringRepresentable {
        NPC, PLAYER;

        public static final Codec<Target> CODEC = StringRepresentable.fromEnum(Target::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.data_condition_target." + getSerializedName();
        }
    }

    public enum Check implements StringRepresentable {
        EXISTS,
        // The data at the path matches. For compounds/lists only the given keys must be there.
        MATCHES,
        GREATER,
        LESS;

        public static final Codec<Check> CODEC = StringRepresentable.fromEnum(Check::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.data_condition_check." + getSerializedName();
        }

        public boolean needsValue() {
            return this != EXISTS;
        }
    }

    public Target target;
    public String path;
    public Check check;
    public String value;
    public final List<List<Program>> branches = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>()));

    public DataCondition(String id, Target target, String path, Check check, String value) {
        super(id);
        this.target = target;
        this.path = path;
        this.check = check;
        this.value = value;
    }

    public static DataCondition createDefault() {
        return new DataCondition(null, Target.NPC, "Tags", Check.MATCHES, "[\"met_player\"]");
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.DATA_CONDITION;
    }

    @Override
    public int branchCount() {
        return 2;
    }

    @Override
    public List<Program> branch(int index) {
        return branches.get(index);
    }

    @Override
    public String branchKey(int index) {
        return KEYS[index];
    }

    @Override
    public Component branchLabel(int index) {
        return Component.translatable("npc_assembler.editor.branch." + LABELS[index]);
    }

    public boolean isValid() {
        return isValid(path, true, check, value);
    }

    // The tags at path in the entity's data (path filled with ${player}/${self}), null when the path is invalid
    // or nothing is there. Also used by the Check entity data value block (DataValue).
    public static @Nullable List<Tag> find(Entity entity, BlockContext context, String path) {
        Optional<NbtPathArgument.NbtPath> parsedPath = EditData.parsePath(context.fill(path));
        if (parsedPath.isEmpty()) {
            return null;
        }
        CompoundTag root = entity.saveWithoutId(new CompoundTag());
        try {
            List<Tag> found = parsedPath.get().get(root);
            return found.isEmpty() ? null : found;
        } catch (CommandSyntaxException e) {
            return null; // nothing at the path
        }
    }

    public static boolean test(Entity entity, BlockContext context, String path, Check check, String value) {
        List<Tag> found = find(entity, context, path);
        if (found == null) {
            return false;
        }
        if (check == Check.EXISTS) {
            return true;
        }
        Optional<Tag> expected = EditData.parseValue(context.fill(value));
        if (expected.isEmpty()) {
            return false;
        }
        for (Tag tag : found) {
            if (matches(check, expected.get(), tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(Check check, Tag expected, Tag actual) {
        if (check == Check.MATCHES) {
            return NbtUtils.compareNbt(expected, actual, true);
        }
        if (!(expected instanceof NumericTag wanted) || !(actual instanceof NumericTag number)) {
            return false;
        }
        if (check == Check.GREATER) {
            return number.getAsDouble() > wanted.getAsDouble();
        }
        return number.getAsDouble() < wanted.getAsDouble();
    }

    // Like isValid(), for the given settings (shared with DataValue).
    static boolean isValid(String path, boolean checks, Check check, String value) {
        if (EditData.parsePath(path).isEmpty()) {
            return false;
        }
        if (!checks || !check.needsValue()) {
            return true;
        }
        Optional<Tag> expected = EditData.parseValue(value);
        return expected.isPresent() && (check == Check.MATCHES || expected.get() instanceof NumericTag);
    }

    @Override
    protected void write(ValueOutput output) {
        if (target != Target.NPC) {
            output.store("target", Target.CODEC, target);
        }
        if (!path.isEmpty()) {
            output.putString("path", path);
        }
        if (check != Check.EXISTS) {
            output.store("check", Check.CODEC, check);
        }
        if (check.needsValue() && !value.isEmpty()) {
            output.putString("value", value);
        }
        writeBranches(output);
    }

    static DataCondition read(String id, ValueInput input) {
        DataCondition block = new DataCondition(id,
                input.read("target", Target.CODEC).orElse(Target.NPC),
                input.getStringOr("path", ""),
                input.read("check", Check.CODEC).orElse(Check.EXISTS),
                input.getStringOr("value", ""));
        block.readBranches(input);
        return block;
    }

    @Override
    public DataCondition copy() {
        DataCondition copy = new DataCondition(id, target, path, check, value);
        for (int i = 0; i < branches.size(); i++) {
            copy.branches.get(i).addAll(copyList(branches.get(i)));
        }
        return copy;
    }
}
