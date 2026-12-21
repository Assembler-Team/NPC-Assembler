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
     * The block's skin. By default {@code <namespace>:textures/gui/editor/block_<path>.png}. It needs a
     * .png.mcmeta with vanilla {@code gui.scaling} (and optional {@code assembler_core.padding}). Its selected look
     * is made in game: the black outline turns white.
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

    /**
     * Short summary shown next to the block's title (or inside a value block).
     *
     * @param block the block being rendered
     * @param program the owning program, or null when rendering a standalone value block
     * @return the summary text
     */
    default String summary(B block, @Nullable NpcProgram program) {
        return "";
    }

    /**
     * True to draw the summary in the warning color (for example a missing target).
     *
     * @param block the block being rendered
     * @param program the owning program, or null when rendering a standalone value block
     * @return true when the summary should use the warning color
     */
    default boolean warning(B block, @Nullable NpcProgram program) {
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
