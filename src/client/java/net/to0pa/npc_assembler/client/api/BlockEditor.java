package net.to0pa.npc_assembler.client.api;

import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jspecify.annotations.Nullable;

/**
 * How a block type looks and is edited in the editor. Register one with {@link BlockEditors#register}.
 */
public interface BlockEditor<B extends Program> {
    /**
     * The block's skin. By default {@code <namespace>:textures/gui/editor/block_<path>.png}, the
     * selected variant the same path ending in {@code _selected.png}. Both need a .png.mcmeta (see Slice).
     */
    default ResourceLocation texture(BlockKind kind) {
        return BlockEditors.defaultTexture(kind);
    }

    /**
     * The skin of this one block, for a value block whose look depends on its settings (e.g. Check entity data's
     * colour follows the value type it returns). {@link #texture(BlockKind)} by default.
     */
    default ResourceLocation blockTexture(B block) {
        return BlockEditors.texture(block.kind());
    }

    /**
     * The color of the block's name, for example white on a dark skin. The theme's block text color by default.
     */
    default int textColor(Theme theme) {
        return theme.blockText;
    }

    /**
     * The color of the block's summary next to its name. The theme's block subtext color by default.
     */
    default int summaryColor(Theme theme) {
        return theme.blockSubtext;
    }

    default String summary(B block, NpcProgram program) {
        return "";
    }

    /**
     * True to draw the summary in the warning color (for example a missing target).
     */
    default boolean warning(B block, NpcProgram program) {
        return false;
    }

    default void buildPanel(BlockPanel panel, B block) {}

    /**
     * For a value block: a picture drawn on the block in place of its summary (e.g. Logic's check and cross),
     * or null to show the summary text.
     */
    default @Nullable ValueIcon valueIcon(B block) {
        return null;
    }

    /**
     * A picture shown on a value block: {@code texture} is {@code width} x {@code height} pixels.
     */
    record ValueIcon(ResourceLocation texture, int width, int height) {
    }

    /**
     * Called when a new block is taken from the palette, before it is placed (e.g. to fill in the player's position).
     */
    default void onCreated(B block) {}
}
