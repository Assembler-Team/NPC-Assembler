package net.to0pa.npc_assembler.api.block;

import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.block.BlockCategories;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A group of blocks in the editor palette (Basic, Advanced, ...). Categories live in
 * {@link NpcAssemblerRegistries#BLOCK_CATEGORIES} and are shown highest {@link #weight} first. The
 * blocks of a category are the registered {@link BlockKind}s whose {@link BlockKind#category} is it.
 * <p>
 * Register one with plain {@link Registry#register}, like any vanilla registry value -> the id is
 * passed only there and read back with {@link #id()}:
 * <pre>{@code
 * ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mymod", "example").
 * public static final BlockCategory EXAMPLE = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, id, new BlockCategory()).
 * }</pre>
 * Addons can also put their blocks in {@link BlockCategories#BASIC} or {@link BlockCategories#ADVANCED}.
 * A category's name comes from the lang key {@code <namespace>.npc_category.<path>}.
 */
public record BlockCategory(int weight) {
    /**
     * A category of weight 0, below any category with a positive weight in the palette.
     */
    public BlockCategory() {
        this(0);
    }

    /**
     * A category of the given weight: in the editor palette, categories with a higher weight sit on
     * top of categories with a lower one (the built-in categories use 10, so they are usually on top).
     */
    public BlockCategory {
    }

    /**
     * The palette ordering weight (0 by default).
     */
    @Override
    public int weight() {
        return weight;
    }

    public static @Nullable BlockCategory get(ResourceLocation id) {
        return NpcAssemblerRegistries.BLOCK_CATEGORIES.get(id);
    }

    /**
     * Every category, highest weight first (registration order within the same weight).
     */
    public static List<BlockCategory> all() {
        List<BlockCategory> all = new ArrayList<>();
        for (BlockCategory category : NpcAssemblerRegistries.BLOCK_CATEGORIES) {
            all.add(category);
        }
        all.sort(Comparator.comparingInt(BlockCategory::weight).reversed());
        return List.copyOf(all);
    }

    /**
     * The id this category was registered under, read back from
     * {@link NpcAssemblerRegistries#BLOCK_CATEGORIES}. Null only before registration.
     */
    public @Nullable ResourceLocation id() {
        return NpcAssemblerRegistries.BLOCK_CATEGORIES.getKey(this);
    }

    public String translationKey() {
        ResourceLocation id = Objects.requireNonNull(id(), "block category is not registered");
        if (id.getNamespace().equals(NpcAssembler.MOD_ID)) {
            return "npc_assembler.editor.palette." + id.getPath();
        }
        return id.getNamespace() + ".npc_category." + id.getPath();
    }

    /**
     * The registered block types in this category, in registration order.
     */
    public List<BlockKind> kinds() {
        List<BlockKind> kinds = new ArrayList<>();
        for (BlockKind kind : NpcAssemblerRegistries.BLOCK_KINDS) {
            if (kind.category == this) {
                kinds.add(kind);
            }
        }
        return List.copyOf(kinds);
    }
}
