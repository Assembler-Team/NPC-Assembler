package net.to0pa.npc_assembler.impl.block;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
//? if >=1.21.5 {
/*import net.minecraft.nbt.NbtOps;
*///?}
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

// Edits the NPC's data like /data: MERGE merges an SNBT compound, MODIFY applies an operation on a path.
@ApiStatus.Internal
public final class EditData extends Program {
    public static final int MAX_LENGTH = 4000;
    public static final int MAX_PATH_LENGTH = 500;

    public enum Mode implements StringRepresentable {
        MERGE, MODIFY;

        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.edit_data_mode." + getSerializedName();
        }
    }

    public enum Operation implements StringRepresentable {
        SET, MERGE, APPEND, PREPEND, INSERT, REMOVE;

        public static final Codec<Operation> CODEC = StringRepresentable.fromEnum(Operation::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.edit_data_operation." + getSerializedName();
        }

        public boolean needsValue() {
            return this != REMOVE;
        }
    }

    private static final MapCodec<EditData> MERGE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("data").forGetter(block -> block.data)
    ).apply(instance, data -> new EditData(null, Mode.MERGE, data, "", Operation.SET, 0)));

    // The modify variant's fields. Data and index only apply to some operations and are not written when unused.
    private static final MapCodec<EditData> MODIFY_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("path").forGetter(block -> block.path),
            Operation.CODEC.fieldOf("operation").forGetter(block -> block.operation),
            Codec.STRING.optionalFieldOf("data", "").forGetter(block -> block.data),
            Codec.INT.optionalFieldOf("index", 0).forGetter(block -> block.index)
    ).apply(instance, (path, operation, data, index) -> new EditData(null, Mode.MODIFY, data, path, operation, index)));

    public Mode mode;
    public String data;
    public String path;
    public Operation operation;
    public int index;

    public EditData(String id, Mode mode, String data, String path, Operation operation, int index) {
        super(id);
        this.mode = mode;
        this.data = data;
        this.path = path;
        this.operation = operation;
        this.index = index;
    }

    public static EditData createDefault() {
        return new EditData(null, Mode.MERGE, "{Glowing:1b}", "", Operation.SET, 0);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.EDIT_DATA;
    }

    public static Optional<CompoundTag> parseCompound(String text) {
        try {
            return Optional.of(TagParser.parseTag(text));
        } catch (CommandSyntaxException e) {
            return Optional.empty();
        }
    }

    public static Optional<Tag> parseValue(String text) {
        try {
            //? if >=1.21.5 {
            /*return Optional.of(TagParser.create(NbtOps.INSTANCE).parseFully(text));
            *///?} else {
            StringReader reader = new StringReader(text);
            Tag value = new TagParser(reader).readValue();
            reader.skipWhitespace();
            return reader.canRead() ? Optional.empty() : Optional.of(value);
            //?}
        } catch (CommandSyntaxException e) {
            return Optional.empty();
        }
    }

    public static Optional<NbtPathArgument.NbtPath> parsePath(String text) {
        try {
            StringReader reader = new StringReader(text);
            NbtPathArgument.NbtPath parsed = new NbtPathArgument().parse(reader);
            return reader.canRead() ? Optional.empty() : Optional.of(parsed);
        } catch (CommandSyntaxException e) {
            return Optional.empty();
        }
    }

    public boolean isValid() {
        if (mode == Mode.MERGE) {
            return parseCompound(data).isPresent();
        }
        if (parsePath(path).isEmpty()) {
            return false;
        }
        if (!operation.needsValue()) {
            return true;
        }
        Optional<Tag> value = parseValue(data);
        return value.isPresent() && (operation != Operation.MERGE || value.get() instanceof CompoundTag);
    }

    /**
     * Merges an SNBT compound into an entity's data. Like /data, players are left alone.
     */
    public static void merge(BlockContext context, Entity entity, String data) {
        rewrite(entity, root -> root.merge(parseCompound(context.fill(data))
                .orElseThrow(() -> new IllegalArgumentException("not an SNBT compound"))));
    }

    /**
     * Changes what is at an NBT path of an entity's data.
     */
    public static void modify(BlockContext context, Entity entity, String path, Operation operation, String value,
                              int index) {
        rewrite(entity, root -> modify(root, context, path, operation, value, index));
    }

    private interface Change {
        void apply(CompoundTag root) throws CommandSyntaxException;
    }

    private static void rewrite(Entity entity, Change change) {
        if (entity instanceof Player) {
            return;
        }
        CompoundTag root = EntityAccess.save(entity);
        try {
            change.apply(root);
        } catch (CommandSyntaxException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not change entity data: {}", e.getMessage());
            return;
        }
        UUID uuid = entity.getUUID();
        EntityAccess.load(entity, root);
        entity.setUUID(uuid);
    }

    private static void modify(CompoundTag root, BlockContext context, String path, Operation operation, String data,
                               int index) throws CommandSyntaxException {
        NbtPathArgument.NbtPath target = parsePath(context.fill(path))
                .orElseThrow(() -> new IllegalArgumentException("invalid NBT path " + path));
        if (operation == Operation.REMOVE) {
            target.remove(root);
            return;
        }
        Tag value = parseValue(context.fill(data)).orElseThrow(() -> new IllegalArgumentException("invalid SNBT value"));
        switch (operation) {
            case SET -> target.set(root, value);
            case MERGE -> {
                if (!(value instanceof CompoundTag compound)) {
                    throw new IllegalArgumentException("merge needs an SNBT compound");
                }
                for (Tag found : target.getOrCreate(root, CompoundTag::new)) {
                    if (found instanceof CompoundTag existing) {
                        existing.merge(compound);
                    }
                }
            }
            case APPEND -> target.insert(-1, root, List.of(value));
            case PREPEND -> target.insert(0, root, List.of(value));
            default -> target.insert(index, root, List.of(value));
        }
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("mode", Mode.CODEC, mode);
        // each mode stores only its own fields, so unused ones are not written
        output.store(mode == Mode.MERGE ? MERGE_CODEC : MODIFY_CODEC, this);
    }

    static EditData read(String id, ValueInput input) {
        Mode mode = input.read("mode", Mode.CODEC).orElseThrow(() -> new IllegalArgumentException("missing mode"));
        EditData block = input.read(mode == Mode.MERGE ? MERGE_CODEC : MODIFY_CODEC)
                .orElseThrow(() -> new IllegalArgumentException("missing edit_data fields"));
        block.id = id;
        return block;
    }

    @Override
    public EditData copy() {
        return new EditData(id, mode, data, path, operation, index);
    }
}
