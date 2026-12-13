package net.to0pa.npc_assembler.api.block;

import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.block.BlockCategories;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.Unknown;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * A type of block: how it is saved, how a new one is made, and where it sits in the palette.
 * Every type is registered once, on both the client and the server, during mod setup into
 * {@link NpcAssemblerRegistries#BLOCK_KINDS} with plain {@link Registry#register}, like vanilla does
 * with {@code EntityTypes}. The built-in ones are the fields of {@link BlockKinds}. The id is given
 * only to {@link Registry#register} and read back with {@link #id()} -> the registry owns it, like
 * with items and blocks. Addons register their own the same way (any registration method for that
 * registry works, e.g. a NeoForge DeferredRegister on {@link NpcAssemblerRegistries#BLOCK_KINDS_KEY}):
 * <pre>{@code
 * ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mymod", "heal").
 * public static final BlockKind HEAL = Registry.register(NpcAssemblerRegistries.BLOCK_KINDS, id,
 *  BlockKind.builder(Heal::read, () -> new Heal(null, 5))
 *  .category(BlockCategories.ADVANCED)
 *  .build()).
 * }</pre>
 * The block's name comes from the lang key {@code <namespace>.npc_block.<path>}, and its editor skin
 * from {@code <namespace>:textures/gui/editor/block_<path>.png} (its selected look is made from it in game).
 */
public final class BlockKind {
    /**
     * True for blocks nothing can be attached under (like Skip to dialog and End).
     */
    public final boolean cap;
    /**
     * The palette category, or null for a block not shown in the palette.
     */
    public final BlockCategory category;
    /**
     * The titled group inside {@link #category} the palette shows it in, or null for none (shown first, under the
     * category's own title).
     */
    public final @Nullable BlockSubcategory subcategory;
    /**
     * True for blocks that only make sense with an entity (like Walk): narrators, which have none, can't use them.
     */
    public final boolean needsEntity;
    private final boolean unknown;
    private final @Nullable ResourceLocation fixedId;
    private final BiFunction<String, ValueInput, ? extends Program> reader;
    private final Supplier<? extends Program> factory;

    private BlockKind(Builder builder, @Nullable ResourceLocation fixedId) {
        this.cap = builder.cap;
        this.category = builder.category;
        this.subcategory = builder.subcategory;
        this.needsEntity = builder.needsEntity;
        this.unknown = builder.unknown;
        this.fixedId = fixedId;
        this.reader = builder.reader;
        this.factory = builder.factory;
    }

    /**
     * The id of the type, for example {@code npc_assembler:dialog} or {@code mymod:heal}: the one it
     * was registered under, read back from {@link NpcAssemblerRegistries#BLOCK_KINDS} (for an
     * {@link #isUnknown() unknown} type, the saved type's id). Null only for a kind that was built
     * but never registered.
     */
    public @Nullable ResourceLocation id() {
        return fixedId != null ? fixedId : NpcAssemblerRegistries.BLOCK_KINDS.getKey(this);
    }

    /**
     * The name saved in programs: the path for NPC Assembler's own blocks, the full id for others.
     */
    public String key() {
        ResourceLocation id = Objects.requireNonNull(id(), "block kind is not registered");
        return id.getNamespace().equals(NpcAssembler.MOD_ID) ? id.getPath() : id.toString();
    }

    /**
     * The type of an {@link Unknown}: not registered, so not in the palette.
     */
    public static BlockKind unknown(String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        Builder builder = new Builder((_id, _input) -> null, () -> null);
        builder.category = null;
        builder.unknown = true;
        return new BlockKind(builder, id != null ? id : NpcAssembler.id("unknown"));
    }

    /**
     * True for the type of a block whose addon is missing.
     */
    public boolean isUnknown() {
        return unknown;
    }

    /**
     * Starts building a block type. A null id from {@code factory} is filled in. Finish with
     * {@link Builder#build()} and register the result into {@link NpcAssemblerRegistries#BLOCK_KINDS}
     * with {@link Registry#register} (or any other registration method for that registry) -> the id
     * is passed only there.
     */
    public static Builder builder(BiFunction<String, ValueInput, ? extends Program> reader,
                                  Supplier<? extends Program> factory) {
        return new Builder(reader, factory);
    }

    /**
     * The type saved as {@code key} (or with the full id), or null when it is not registered.
     */
    public static @Nullable BlockKind byKey(String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        BlockKind kind = id == null ? null : NpcAssemblerRegistries.BLOCK_KINDS.get(id);
        if (kind == null && !key.contains(":")) {
            // bare paths name NPC Assembler's own blocks
            kind = NpcAssemblerRegistries.BLOCK_KINDS.get(NpcAssembler.id(key));
        }
        return kind;
    }

    public String translationKey() {
        if (unknown) {
            return "npc_assembler.block.unknown";
        }
        ResourceLocation id = Objects.requireNonNull(id(), "block kind is not registered");
        if (id.getNamespace().equals(NpcAssembler.MOD_ID)) {
            return "npc_assembler.block." + id.getPath();
        }
        return id.getNamespace() + ".npc_block." + id.getPath();
    }

    public Program create() {
        return factory.get();
    }

    Program read(String blockId, ValueInput input) {
        return reader.apply(blockId, input);
    }

    @Override
    public String toString() {
        return String.valueOf(id());
    }

    public static final class Builder {
        private final BiFunction<String, ValueInput, ? extends Program> reader;
        private final Supplier<? extends Program> factory;
        private boolean cap;
        private BlockCategory category = BlockCategories.ADVANCED;
        private @Nullable BlockSubcategory subcategory;
        private boolean needsEntity;
        private boolean unknown;

        private Builder(BiFunction<String, ValueInput, ? extends Program> reader,
                        Supplier<? extends Program> factory) {
            this.reader = Objects.requireNonNull(reader, "reader");
            this.factory = Objects.requireNonNull(factory, "factory");
        }

        /**
         * Nothing can be attached under this block, and the program ends after it (unless it jumps).
         */
        public Builder cap() {
            this.cap = true;
            return this;
        }

        /**
         * The palette category ({@link BlockCategories#ADVANCED} by default), or null to hide it from the palette.
         */
        public Builder category(BlockCategory category) {
            this.category = category;
            return this;
        }

        /**
         * The titled group of its category the palette shows it in (none by default).
         */
        public Builder subcategory(@Nullable BlockSubcategory subcategory) {
            this.subcategory = subcategory;
            return this;
        }

        /**
         * The block acts on the NPC's entity, so narrators (dialogs without an entity) can't use it: the narrator
         * editor grays it out in the palette.
         */
        public Builder needsEntity() {
            this.needsEntity = true;
            return this;
        }

        /**
         * Builds the type. Register the result into {@link NpcAssemblerRegistries#BLOCK_KINDS} yourself
         * with {@link Registry#register} (or any other registration method for that registry). The id
         * is given only at registration and read back with {@link BlockKind#id()}.
         */
        public BlockKind build() {
            return new BlockKind(this, null);
        }
    }
}
