package net.to0pa.npc_assembler.impl.block;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

// An entry in the editor's Pinned or server-wide Bundle palette:
// - Type: a pinned block kind by registry id; dragging it out creates a fresh default block.
// - Data: a snapshot of one or more blocks with their settings and an optional name; dragging it out copies them.
// Encodes uniformly as a compound/object in both NBT and JSON so homogeneous NBT lists work across MC versions.
@ApiStatus.Internal
public sealed interface BlockPin permits BlockPin.Type, BlockPin.Data {
    int MAX_NAME_LENGTH = 64;

    Codec<Type> TYPE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("type").forGetter(Type::typeId)
    ).apply(instance, Type::new));
    Codec<Data> DATA_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(Data::name),
            Program.CODEC.listOf().fieldOf("blocks").forGetter(Data::blocks)
    ).apply(instance, Data::new));
    Codec<BlockPin> CODEC = Codec.either(TYPE_CODEC, DATA_CODEC).xmap(
            either -> either.map(type -> type, data -> data),
            pin -> pin instanceof Type type ? Either.left(type) : Either.right((Data) pin));
    Codec<List<BlockPin>> LIST_CODEC = CODEC.listOf();
    Codec<List<BlockPin>> ENTRIES_CODEC = LIST_CODEC.fieldOf("entries").codec();

    boolean hasData();

    String name();

    Optional<BlockKind> kind();

    List<Program> blocks();

    List<Program> copy();

    boolean valid();

    boolean sameContent(BlockPin other);

    static Optional<BlockPin> ofKind(BlockKind kind) {
        Objects.requireNonNull(kind, "kind");

        ResourceLocation id = kind.id();
        return id == null ? Optional.empty() : Optional.of(new Type(id.toString()));
    }

    static BlockPin ofTypeId(String typeId) {
        return new Type(Objects.requireNonNull(typeId, "typeId"));
    }

    // Snapshots blocks now (copying clears transient Program.label so random block ids are omitted).
    static BlockPin ofData(String name, List<Program> blocks) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(blocks, "blocks");

        return new Data(cleanName(name), Program.copyList(blocks));
    }

    static String cleanName(String name) {
        String trimmed = name.trim();
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
    }

    // Encodes a clean copy of blocks (label = false, so random block ids are omitted while ItemSpec ids remain).
    static Tag canonicalBlocks(List<Program> blocks) {
        List<Program> clean = Program.copyList(blocks);
        return Program.CODEC.listOf().encodeStart(NbtOps.INSTANCE, clean)
                .resultOrPartial(NpcAssembler.LOGGER::warn)
                .orElseGet(ListTag::new);
    }

    static boolean containsUnknown(List<Program> blocks) {
        for (Program block : blocks) {
            if (containsUnknown(block)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsUnknown(Program block) {
        if (block instanceof Unknown) {
            return true;
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null && containsUnknown(value)) {
                return true;
            }
        }
        for (int i = 0; i < block.savedBranchCount(); i++) {
            if (containsUnknown(block.branch(i))) {
                return true;
            }
        }
        return false;
    }

    record Type(String typeId) implements BlockPin {
        public Type {
            Objects.requireNonNull(typeId, "typeId");
        }

        @Override
        public boolean hasData() {
            return false;
        }

        @Override
        public String name() {
            return "";
        }

        @Override
        public Optional<BlockKind> kind() {
            return Optional.ofNullable(BlockKind.byKey(typeId));
        }

        @Override
        public List<Program> blocks() {
            return List.of();
        }

        @Override
        public List<Program> copy() {
            return List.of();
        }

        @Override
        public boolean valid() {
            return kind().isPresent();
        }

        @Override
        public boolean sameContent(BlockPin other) {
            return other instanceof Type type && typeId.equals(type.typeId);
        }
    }

    final class Data implements BlockPin {
        private final String name;
        private final List<Program> blocks;
        private volatile @Nullable Tag canonical;

        public Data(String name, List<Program> blocks) {
            this.name = cleanName(Objects.requireNonNull(name, "name"));
            this.blocks = List.copyOf(Objects.requireNonNull(blocks, "blocks"));
        }

        @Override
        public boolean hasData() {
            return true;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Optional<BlockKind> kind() {
            return Optional.empty();
        }

        @Override
        public List<Program> blocks() {
            return blocks;
        }

        @Override
        public List<Program> copy() {
            List<Program> copies = new ArrayList<>(blocks.size());
            for (Program block : blocks) {
                copies.add(block.duplicate());
            }
            return copies;
        }

        @Override
        public boolean valid() {
            return !blocks.isEmpty() && !containsUnknown(blocks);
        }

        public Data withName(String newName) {
            Data renamed = new Data(newName, blocks);
            renamed.canonical = canonical;
            return renamed;
        }

        public Tag canonical() {
            Tag tag = canonical;
            if (tag == null) {
                canonical = tag = canonicalBlocks(blocks);
            }
            return tag;
        }

        public boolean sameBlocks(Tag canonicalTarget) {
            return canonical().equals(canonicalTarget);
        }

        @Override
        public boolean sameContent(BlockPin other) {
            return other instanceof Data data && canonical().equals(data.canonical());
        }
    }
}
