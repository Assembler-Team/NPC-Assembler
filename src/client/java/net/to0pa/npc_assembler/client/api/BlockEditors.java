package net.to0pa.npc_assembler.client.api;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.impl.editor.BlockPainter;
import net.to0pa.npc_assembler.client.impl.editor.BuiltinEditors;
import net.to0pa.npc_assembler.impl.block.BlockKinds;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The editors of block types, keyed by the type's id. Register yours during client setup with {@link #register}.
 */
public final class BlockEditors {
    private static final BlockEditor<Program> NONE = new BlockEditor<>() {
    };
    // keyed by the block type's id, like a registry. A plain map because this client-only table is
    // never root-registered, so no loader ever freezes it (vanilla Registry.get needs bound holders)
    private static final Map<ResourceLocation, BlockEditor<?>> EDITORS = new HashMap<>();
    private static final Map<BlockKind, ResourceLocation> TEXTURES = new HashMap<>();

    private BlockEditors() {}

    public static synchronized <B extends Program> void register(BlockKind kind, BlockEditor<B> editor) {
        EDITORS.put(kind.id(), editor);
        TEXTURES.remove(kind);
        SHAPES.remove(kind);
    }

    /**
     * The editor of a block's type (one that does nothing when none is registered).
     */
    @SuppressWarnings("unchecked")
    public static <B extends Program> BlockEditor<B> get(BlockKind kind) {
        BuiltinEditors.init();
        if (kind.isUnknown()) {
            return (BlockEditor<B>) BuiltinEditors.UNKNOWN;
        }
        BlockEditor<?> editor = EDITORS.get(kind.id());

        return (BlockEditor<B>) (editor != null ? editor : NONE);
    }

    public static <B extends Program> BlockEditor<B> of(B block) {
        return get(block.kind());
    }

    public static ResourceLocation texture(BlockKind kind) {
        if (kind.isUnknown()) {
            return BlockPainter.UNKNOWN;
        }
        ResourceLocation texture = TEXTURES.get(kind);
        if (texture == null) {
            texture = get(kind).texture(kind);
            TEXTURES.put(kind, texture);
        }
        return texture;
    }

    private static final Map<BlockKind, ResourceLocation[]> SHAPES = new HashMap<>();

    /**
     * The pieces of a block with outputs (C shape): header, left arm, footer, output bar. By default
     * {@code _developped}, {@code _arm}, {@code _footer} and {@code _branch} next to the block's skin.
     * the Dialog block's pieces are used for any that is missing.
     */
    public static ResourceLocation[] shape(BlockKind kind) {
        ResourceLocation[] shape = SHAPES.get(kind);
        if (shape == null) {
            ResourceLocation[] fallback = {BlockPainter.DIALOG_OPEN, BlockPainter.DIALOG_ARM, BlockPainter.DIALOG_FOOTER, BlockPainter.ANSWER};
            if (kind == BlockKinds.DIALOG || kind.isUnknown()) {
                shape = fallback;
            } else {
                ResourceLocation skin = texture(kind);
                String base = skin.getPath().replace(".png", "");
                String[] suffixes = {"_developped", "_arm", "_footer", "_branch"};
                shape = new ResourceLocation[4];
                var resources = Minecraft.getInstance().getResourceManager();
                for (int i = 0; i < 4; i++) {
                    ResourceLocation piece = ResourceLocation.tryParse(skin.getNamespace() + ":" + base + suffixes[i] + ".png");
                    shape[i] = piece != null && resources.getResource(piece).isPresent() ? piece : fallback[i];
                }
            }
            SHAPES.put(kind, shape);
        }
        return shape;
    }

    public static ResourceLocation defaultTexture(BlockKind kind) {
        ResourceLocation id = Objects.requireNonNull(kind.id(), "block kind is not registered");
        return ResourceLocation.tryParse(id.getNamespace() + ":textures/gui/editor/block_" + id.getPath() + ".png");
    }

    /**
     * Drops the cached block shape textures, so they are re-resolved against the current resource packs.
     * Called on every client resource reload (registered in {@code ClientHooks.init}).
     */
    public static void clearShapeCache() {
        SHAPES.clear();
        BlockPainter.clearHoleCache();
    }
}
