package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.core.HolderLookup;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.block.SetVariable;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.block.InlineValue;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.impl.block.SlotValue;
import net.to0pa.npc_assembler.impl.block.BlockValue;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.client.impl.Slice;
import net.to0pa.npc_assembler.client.impl.SelectedTextures;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

// Draws editor blocks. Blocks are drawn top to bottom, so a block's top hole shows the bump of the
// block above. Every skin is cut per its .png.mcmeta (see Slice).
@ApiStatus.Internal
public final class BlockPainter {
    public static final ResourceLocation BASE = tex("block_base");
    public static final ResourceLocation DIALOG_OPEN = tex("block_dialog_developped");
    public static final ResourceLocation DIALOG_ARM = tex("block_dialog_arm");
    public static final ResourceLocation DIALOG_FOOTER = tex("block_dialog_footer");
    public static final ResourceLocation ANSWER = tex("block_answer");
    public static final ResourceLocation UNKNOWN = tex("block_unknown");
    public static final ResourceLocation DROP_LINE = tex("drop_line");
    // the hole of an external setting: outline and shading (transparent inside), and a mask of its inside
    public static final ResourceLocation HOLE = tex("value_hole");
    public static final ResourceLocation HOLE_INSIDE = tex("value_hole_inside");
    // the hole's shading, as white masks tinted with the shading colors of the block the hole is in
    public static final ResourceLocation HOLE_DARK = tex("value_hole_dark");
    public static final ResourceLocation HOLE_LIGHT = tex("value_hole_light");
    // the pointy hole of Logic settings (same layers)
    public static final ResourceLocation LOGIC_HOLE = tex("value_hole_logic");
    public static final ResourceLocation LOGIC_HOLE_INSIDE = tex("value_hole_logic_inside");
    public static final ResourceLocation LOGIC_HOLE_DARK = tex("value_hole_logic_dark");
    public static final ResourceLocation LOGIC_HOLE_LIGHT = tex("value_hole_logic_light");

    // A hole's look: its layers, the texture's size, and the columns kept on the left and right when it is
    // stretched wider (the column after the left ones is repeated).
    record HoleShape(ResourceLocation outline, ResourceLocation inside, ResourceLocation dark, ResourceLocation light,
                     int texW, int texH, int left, int right, int plainTop, int plainBottom) {
    }

    static final HoleShape ROUND_HOLE = new HoleShape(HOLE, HOLE_INSIDE, HOLE_DARK, HOLE_LIGHT,
            EditorLayout.HOLE_TEX_W, EditorLayout.HOLE_H, 5, 5, 2, 15);
    static final HoleShape POINTY_HOLE = new HoleShape(LOGIC_HOLE, LOGIC_HOLE_INSIDE, LOGIC_HOLE_DARK, LOGIC_HOLE_LIGHT,
            40, EditorLayout.LOGIC_HOLE_H, 6, 5, 3, 16);

    static HoleShape holeShape(ValueType<?> type) {
        return EditorLayout.pointy(type) ? POINTY_HOLE : ROUND_HOLE;
    }

    private BlockPainter() {}

    private static ResourceLocation tex(String name) {
        return NpcAssembler.id("textures/gui/editor/" + name + ".png");
    }

    static ResourceLocation skin(BlockKind kind) {
        return BlockEditors.texture(kind);
    }

    // A value block's skin: its editor's texture for that block (see BlockEditor#blockTexture).
    static ResourceLocation valueSkin(ValueBlock<?> value) {
        try {
            BlockEditor<Program> editor = BlockEditors.of(value);
            return editor.blockTexture(value);
        } catch (RuntimeException e) {
            return skin(value.kind());
        }
    }

    // what the canvas coordinates of (0, 0) are where blocks are drawn: (0, 0) on the canvas, the dragged block's
    // canvas position while it is dragged, so the canvas pattern inside its holes lines up with the canvas around it
    private static int patternX;
    private static int patternY;
    private static final int PALETTE_HOLE_COLOR = 0xFFC6C6C6;
    // outline of a hole that doesn't take the dragged value block
    private static final int WRONG_COLOR = 0xFF3B3B;

    static void setPatternOrigin(int x, int y) {
        patternX = x;
        patternY = y;
    }

    // true while palette previews are drawn: their holes are not see-through (there is no canvas behind them)
    private static boolean palette;
    // the empty output of a palette preview with outputs
    private static final int PREVIEW_BODY_H = 6;

    // Height of a block's palette preview (see drawPreview).
    static int previewHeight(Program block) {
        if (block instanceof ValueBlock<?> value) {
            return EditorLayout.valueHeight(value);
        }
        return EditorLayout.headerHeight(block) + EditorLayout.barHeight(block, 0) + PREVIEW_BODY_H + EditorLayout.ANSWER_GAP
                + EditorLayout.FOOTER_H;
    }

    // A block drawn in the palette like on the canvas: a value block with its holes, or a block with outputs with
    // only its first output (empty), w wide.
    static void drawPreview(GuiGraphics graphics, Font font, Program block, int x, int y, int w) {
        palette = true;
        try {
            if (block instanceof ValueBlock<?> value) {
                drawValue(graphics, font, value, x, y, false, true);
                return;
            }
            Theme theme = Theme.get();
            ResourceLocation[] shape = BlockEditors.shape(block.kind());
            int header = EditorLayout.headerHeight(block);
            int overlap = EditorLayout.OVERLAP;
            int h = previewHeight(block);
            int barH = EditorLayout.barHeight(block, 0);
            GuiUtil.slicedShadowed(graphics, shape[0], x, y, w, header + overlap);
            if (EditorLayout.titleless(block)) {
                drawBarBottom(graphics, shape[3], x, y, w, header + overlap);
            }
            GuiUtil.slicedShadowed(graphics, shape[1], x, y + header, EditorLayout.ARM_W, h - header - EditorLayout.FOOTER_H);
            GuiUtil.slicedShadowed(graphics, shape[2], x, y + h - EditorLayout.FOOTER_H, w, EditorLayout.FOOTER_H + overlap);
            int cy = y + header;
            if (barH > 0) {
                GuiUtil.slicedShadowed(graphics, shape[3], x, cy, w, barH + overlap);
            }
            List<List<ExternalSetting<?>>> barLines = block.externalLines(0);
            if (barLines.isEmpty()) {
                graphics.drawString(font, font.plainSubstrByWidth(block.branchLabel(0).getString(), w - 14),
                        x + EditorLayout.BAR_TEXT_X, cy + 4, theme.blockText, false);
            } else {
                graphics.flush();
                drawLineList(graphics, font, block, barLines, x + EditorLayout.BAR_TEXT_X,
                        x + EditorLayout.barHoleColumn(block, 0), EditorLayout.barLinesTop(block, 0, y, cy), theme.blockText, false);
            }
            if (EditorLayout.titleless(block)) {
                return;
            }
            BlockEditor<Program> editor = BlockEditors.of(block);
            String title = Component.translatable(block.kind().translationKey()).getString();
            graphics.drawString(font, font.plainSubstrByWidth(title, w - 10), x + 6, y + EditorLayout.TEXT_Y,
                    editor.textColor(theme), theme.blockTextShadow != 0);
        } finally {
            palette = false;
        }
    }

    // The bottom band of the output bar piece (with its bump into the output), over the bottom of a header piece
    // drawn h tall at y: for a block whose first output's bar is its header (Condition), so it has the bump too.
    private static void drawBarBottom(GuiGraphics graphics, ResourceLocation tex, int x, int y, int w, int h) {
        Slice slice = Slice.of(tex);
        int tw = slice.width;
        int th = slice.height;
        int band = slice.bottom;
        int left = slice.left;
        int right = slice.right;
        int top = y + h + slice.padBottom - band;
        GuiUtil.withShadow(graphics, () -> {
            graphics.blit(tex, x, top, left, band, 0, th - band, left, band, tw, th);
            if (w > left + right) {
                graphics.blit(tex, x + left, top, w - left - right, band, left, th - band, 1, band, tw, th);
            }
            graphics.blit(tex, x + w - right, top, right, band, tw - right, th - band, right, band, tw, th);
        });
    }

    static void drawHat(GuiGraphics graphics, Font font, NpcProgram program, int x, int y, boolean selected) {
        Theme theme = Theme.get();
        GuiUtil.slicedShadowed(graphics, look(BASE, selected), x, y, EditorLayout.BLOCK_W, EditorLayout.HAT_H + EditorLayout.OVERLAP);
        graphics.drawString(font, Component.translatable("npc_assembler.editor.base"), x + 6, y + 6, theme.blockText, theme.blockTextShadow != 0);
        graphics.fill(x + 6, y + 18, x + 14, y + 26, 0xFF000000);
        graphics.fill(x + 7, y + 19, x + 13, y + 25, 0xFF000000 | program.info.nameColor);
        graphics.drawString(font, font.plainSubstrByWidth(program.info.name, EditorLayout.BLOCK_W - 24), x + 18, y + 18,
                theme.blockText, theme.blockTextShadow != 0);
    }

    static void drawStack(GuiGraphics graphics, Font font, List<Program> stack, int x, int y, NpcProgram program) {
        for (Program block : stack) {
            drawBlock(graphics, font, block, x, y, program, false);
            graphics.flush();
            if (block.branchCount() > 0) {
                int cy = y + EditorLayout.headerHeight(block);
                for (int branch = 0; branch < block.branchCount(); branch++) {
                    cy += EditorLayout.answerTop(branch) + EditorLayout.barHeight(block, branch);
                    drawStack(graphics, font, block.branch(branch), x + EditorLayout.BODY_INDENT, cy, program);
                    cy += EditorLayout.bodyHeight(block.branch(branch));
                }
            }
            y += EditorLayout.height(block);
        }
    }

    // while true, the selected look is the multi-selection's blue outline instead of the white one
    private static boolean blue;

    // A block of the multi-selection (Shift / Ctrl + click): drawn with a blue outline.
    static void drawBlockBlue(GuiGraphics graphics, Font font, Program block, int x, int y, NpcProgram program) {
        blue = true;
        try {
            drawBlock(graphics, font, block, x, y, program, true);
        } finally {
            blue = false;
        }
    }

    static void drawBlock(GuiGraphics graphics, Font font, Program block, int x, int y, NpcProgram program, boolean selected) {
        Theme theme = Theme.get();
        if (block instanceof ValueBlock<?> value) {
            drawValue(graphics, font, value, x, y, selected, true);
            return;
        }
        int w = EditorLayout.width(block);
        int h = EditorLayout.height(block);
        ResourceLocation skin = skin(block.kind());
        if (block.branchCount() > 0) {
            ResourceLocation[] shape = BlockEditors.shape(block.kind());
            int overlap = EditorLayout.OVERLAP;
            int header = EditorLayout.headerHeight(block);
            GuiUtil.slicedShadowed(graphics, look(shape[0], selected), x, y, w, header + overlap);
            if (EditorLayout.titleless(block)) {
                drawBarBottom(graphics, look(shape[3], selected), x, y, w, header + overlap);
            }
            GuiUtil.slicedShadowed(graphics, look(shape[1], selected), x, y + header, EditorLayout.ARM_W,
                    h - header - EditorLayout.FOOTER_H);
            GuiUtil.slicedShadowed(graphics, look(shape[2], selected), x, y + h - EditorLayout.FOOTER_H, w, EditorLayout.FOOTER_H + overlap);
            int cy = y + header;
            for (int branch = 0; branch < block.branchCount(); branch++) {
                cy += EditorLayout.answerTop(branch);
                int barH = EditorLayout.barHeight(block, branch);
                if (barH > 0) {
                    GuiUtil.slicedShadowed(graphics, look(shape[3], selected), x, cy, w, barH + overlap);
                }
                List<List<ExternalSetting<?>>> barLines = block.externalLines(branch);
                if (barLines.isEmpty()) {
                    String text = block.branchLabel(branch).getString();
                    graphics.drawString(font, font.plainSubstrByWidth(text, w - 14), x + EditorLayout.BAR_TEXT_X, cy + 4, theme.blockText, false);
                } else {
                    // the bar's setting is external: its name, then its hole (drawn after the bar's text color)
                    graphics.flush();
                    drawLineList(graphics, font, block, barLines, x + EditorLayout.BAR_TEXT_X,
                            x + EditorLayout.barHoleColumn(block, branch), EditorLayout.barLinesTop(block, branch, y, cy),
                            theme.blockText, false);
                }
                cy += barH + EditorLayout.bodyHeight(block.branch(branch));
            }
        } else {
            GuiUtil.slicedShadowed(graphics, look(skin, selected), x, y, w, h + EditorLayout.OVERLAP);
        }
        if (EditorLayout.titleless(block)) {
            return; // its first output's bar is its top row
        }
        String title = Component.translatable(block.kind().translationKey()).getString();
        int titleW = font.width(title);
        BlockEditor<Program> editor = BlockEditors.of(block);
        graphics.drawString(font, title, x + 6, y + EditorLayout.TEXT_Y, editor.textColor(theme), theme.blockTextShadow != 0);
        // the summary repeats the settings, so it is hidden once a setting is external (its value is on the block)
        // (Set variable: its value hole is always there, so its name shows unless the name is external too)
        boolean hidden = block instanceof SetVariable set ? set.hasExternalName() : block.hasExternal();
        String summary = hidden ? "" : summary(block, program);
        boolean warn;
        try {
            warn = BlockEditors.of(block).warning(block, program);
        } catch (RuntimeException e) {
            warn = true;
        }
        graphics.drawString(font, font.plainSubstrByWidth(summary, w - titleW - 18), x + titleW + 12, y + EditorLayout.TEXT_Y,
                warn ? theme.colorWarning : editor.summaryColor(theme), false);
        drawLines(graphics, font, block, x, y, program, editor.textColor(theme));
    }

    // The external settings' lines: the line's name, then its holes. A value block sits on its hole, whose
    // outline it overlaps (the hole's shading still shows around it).
    private static void drawLines(GuiGraphics graphics, Font font, Program block, int x, int y, NpcProgram program, int color) {
        List<List<ExternalSetting<?>>> lines = block.externalLines();
        if (!lines.isEmpty()) {
            drawLineList(graphics, font, block, lines, x + EditorLayout.LINE_TEXT_X, x + EditorLayout.holeColumn(block),
                    y + EditorLayout.linesTop(), color, Theme.get().blockTextShadow != 0);
        }
    }

    // Lines of holes: each line's name at textX, its holes from column, the first line at top, each next one below.
    private static void drawLineList(GuiGraphics graphics, Font font, Program block, List<List<ExternalSetting<?>>> lines,
                                     int textX, int column, int top, int color, boolean shadow) {
        int nextY = top;
        for (List<ExternalSetting<?>> line : lines) {
            int lineY = nextY;
            nextY += EditorLayout.lineHeight(block, line);
            graphics.drawString(font, EditorLayout.lineLabel(line), textX, lineY + EditorLayout.labelTop(block, line), color, shadow);
            int holeX = column;
            for (ExternalSetting<?> setting : line) {
                int w = EditorLayout.slotWidth(block, setting);
                drawFilledHole(graphics, font, block, setting, holeX, lineY + EditorLayout.holeTop(block, line, setting), w);
                holeX += w + EditorLayout.SLOT_GAP;
            }
        }
        graphics.flush();
    }

    // A setting's hole at (x, y), and the value block in it if any.
    private static void drawFilledHole(GuiGraphics graphics, Font font, Program block, ExternalSetting<?> setting, int x, int y, int w) {
        drawHole(graphics, block, EditorLayout.holeType(block, setting), x, y, w, EditorLayout.holeHeight(block, setting), false, false);
        ValueBlock<?> value = block.input(setting.key());
        if (value != null) {
            // no drop shadow in a hole: it would cover the hole's shading
            drawValue(graphics, font, value, x, y + 1, false, false);
            graphics.flush();
        }
    }

    // A hole w wide for values of type: see-through (the canvas pattern inside), the outline around. highlighted = a
    // value block is about to drop in. The canvas pattern is drawn in canvas units, so x and y must be canvas coordinates.
    // wrong: a dragged value block that doesn't fit is near (red outline).
    static void drawHole(GuiGraphics graphics, Program owner, ValueType<?> type, int x, int y, int w, int h, boolean highlighted,
                         boolean wrong) {
        HoleShape shape = holeShape(type);
        int texW = shape.texW();
        int stretch = w - texW;
        int[][] rows = holeRows(shape, h);
        graphics.flush();
        Slice tile = Slice.of(EditorSkin.BACKGROUND);
        int tw = Math.max(1, tile.width);
        int th = Math.max(1, tile.height);
        for (int[] run : holeInside(shape.inside())) {
            int px0 = x + run[0];
            int end = px0 + run[2] + stretch;
            for (int[] part : rows) {
                if (run[1] < part[1] || run[1] >= part[1] + part[2]) {
                    continue;
                }
                // the texture row run[1] lands on these hole rows
                int first = part[0] + (part[2] == part[3] ? run[1] - part[1] : 0);
                int count = part[2] == part[3] ? 1 : part[3];
                for (int row = first; row < first + count; row++) {
                    int py = y + row;
                    if (palette) {
                        graphics.fill(px0, py, end, py + 1, PALETTE_HOLE_COLOR); // no canvas behind the palette
                        continue;
                    }
                    int v = Math.floorMod(py + patternY, th);
                    int px = px0;
                    while (px < end) {
                        int u = Math.floorMod(px + patternX, tw);
                        int len = Math.min(end - px, tw - u);
                        graphics.blit(EditorSkin.BACKGROUND, px, py, u, v, len, 1, tw, th);
                        px += len;
                    }
                }
            }
        }
        graphics.flush();
        if (!palette) {
            // no cast shadow in the palette's holes (To0pa)
            drawHoleShadow(graphics, shape, x, y, w, h, rows, stretch);
        }
        RenderSystem.enableBlend();
        int[] shading = shading(skin(owner.kind()));
        blitHole(graphics, shape, shape.dark(), x, y, w, rows, shading[0]);
        blitHole(graphics, shape, shape.light(), x, y, w, rows, shading[1]);
        // the red outline: the white one tinted
        blitHole(graphics, shape, look(shape.outline(), highlighted || wrong), x, y, w, rows, wrong ? WRONG_COLOR : 0xFFFFFF);
        RenderSystem.disableBlend();
    }

    // The shadow the block casts into its hole (the theme's block shadow, offset like the blocks' own): the inside
    // pixels whose spot offset up-left lies outside the inside (on the block's body) are shaded.
    private static void drawHoleShadow(GuiGraphics graphics, HoleShape shape, int x, int y, int w, int h, int[][] rows, int stretch) {
        Theme theme = Theme.get();
        int offset = theme.uiShadowOffset;
        int color = theme.uiShadow;
        if (offset <= 0 || (color >>> 24) == 0 || w <= 0 || h <= 0) {
            return;
        }
        boolean[][] inside = new boolean[h][w];
        for (int[] run : holeInside(shape.inside())) {
            for (int[] part : rows) {
                if (run[1] < part[1] || run[1] >= part[1] + part[2]) {
                    continue;
                }
                int first = part[0] + (part[2] == part[3] ? run[1] - part[1] : 0);
                int count = part[2] == part[3] ? 1 : part[3];
                for (int row = first; row < first + count && row < h; row++) {
                    for (int col = Math.max(0, run[0]); col < Math.min(w, run[0] + run[2] + stretch); col++) {
                        inside[row][col] = true;
                    }
                }
            }
        }
        for (int row = 0; row < h; row++) {
            int start = -1;
            for (int col = 0; col <= w; col++) {
                boolean shaded = col < w && inside[row][col]
                        && (row - offset < 0 || col - offset < 0 || !inside[row - offset][col - offset]);
                if (shaded && start < 0) {
                    start = col;
                } else if (!shaded && start >= 0) {
                    graphics.fill(x + start, y + row, x + col, y + row + 1, color);
                    start = -1;
                }
            }
        }
        graphics.flush();
    }

    // How the hole texture's rows make a hole h tall: {to row, from row, rows, drawn rows}. A taller hole (for the
    // item slot value blocks, or a taller value block in it) repeats its plain rows above and below the side shapes.
    private static int[][] holeRows(HoleShape shape, int h) {
        return rows(shape.texH(), shape.plainTop(), shape.plainBottom(), h);
    }

    // A texture texH tall drawn h tall: rows plainTop and plainBottom (plain, nothing but the sides in them) are
    // repeated to fill the extra height, half above the middle, half below. Parts are {to row, from row, rows, drawn rows}.
    static int[][] rows(int texH, int plainTop, int plainBottom, int h) {
        int extra = Math.max(0, h - texH);
        if (extra == 0) {
            return new int[][]{{0, 0, texH, texH}};
        }
        int above = extra / 2;
        int below = extra - above;
        return new int[][]{
                {0, 0, plainTop, plainTop},
                {plainTop, plainTop, 1, 1 + above},
                {plainTop + 1 + above, plainTop + 1, plainBottom - plainTop - 1, plainBottom - plainTop - 1},
                {plainBottom + above, plainBottom, 1, 1 + below},
                {plainBottom + 1 + extra, plainBottom + 1, texH - plainBottom - 1, texH - plainBottom - 1}};
    }

    // One layer of the hole, w wide, tinted: 3 columns (the shape's left columns, the next column stretched, its
    // right columns), each in the row parts of holeRows.
    private static void blitHole(GuiGraphics graphics, HoleShape shape, ResourceLocation tex, int x, int y, int w, int[][] rows, int rgb) {
        int texW = shape.texW();
        int texH = shape.texH();
        int left = shape.left();
        int right = shape.right();
        GuiUtil.shaderColor((rgb >> 16 & 0xFF) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, 1.0F);
        for (int[] part : rows) {
            int py = y + part[0];
            graphics.blit(tex, x, py, left, part[3], 0, part[1], left, part[2], texW, texH);
            if (w > left + right) {
                graphics.blit(tex, x + left, py, w - left - right, part[3], left, part[1], 1, part[2], texW, texH);
            }
            graphics.blit(tex, x + w - right, py, right, part[3], texW - right, part[1], right, part[2], texW, texH);
        }
        graphics.flush();
        GuiUtil.resetShaderColor();
    }

    private static final Map<ResourceLocation, int[]> SHADING = new HashMap<>();

    // {dark, light} shading colors (0xRRGGBB) of a block skin: of its opaque colors other than black, the most
    // used is the fill; of the next two, the darker is the shade and the lighter the highlight.
    private static int[] shading(ResourceLocation skin) {
        return SHADING.computeIfAbsent(skin, texture -> {
            int[] fallback = {0xE59B10, 0xFBF7B7};
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture);
                 NativeImage image = NativeImage.read(in)) {
                Map<Integer, Integer> counts = new HashMap<>();
                for (int py = 0; py < image.getHeight(); py++) {
                    for (int px = 0; px < image.getWidth(); px++) {
                        int abgr = image.getPixelRGBA(px, py);
                        int rgb = (abgr & 0xFF) << 16 | (abgr >> 8 & 0xFF) << 8 | (abgr >> 16 & 0xFF);
                        if (abgr >>> 24 == 255 && rgb != 0) {
                            counts.merge(rgb, 1, Integer::sum);
                        }
                    }
                }
                List<Integer> colors = new ArrayList<>(counts.keySet());
                colors.sort((a, b) -> counts.get(b) - counts.get(a));
                if (colors.size() < 3) {
                    return fallback;
                }
                int one = colors.get(1);
                int two = colors.get(2);
                return luminance(one) <= luminance(two) ? new int[]{one, two} : new int[]{two, one};
            } catch (IOException | RuntimeException e) {
                NpcAssembler.LOGGER.warn("Could not read the shading of {}", texture, e);
                return fallback;
            }
        });
    }

    private static int luminance(int rgb) {
        return (rgb >> 16 & 0xFF) * 299 + (rgb >> 8 & 0xFF) * 587 + (rgb & 0xFF) * 114;
    }

    private static final Map<ResourceLocation, List<int[]>> HOLE_INSIDE_RUNS = new HashMap<>();

    // The inside of a hole, from its mask (value_hole_inside.png): one {x, y, length} run per opaque stretch of a row.
    private static List<int[]> holeInside(ResourceLocation mask) {
        return HOLE_INSIDE_RUNS.computeIfAbsent(mask, texture -> {
            List<int[]> runs = new ArrayList<>();
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture);
                 NativeImage image = NativeImage.read(in)) {
                for (int row = 0; row < image.getHeight(); row++) {
                    int start = -1;
                    for (int col = 0; col <= image.getWidth(); col++) {
                        boolean inside = col < image.getWidth() && alpha(image, col, row) > 0;
                        if (inside && start < 0) {
                            start = col;
                        } else if (!inside && start >= 0) {
                            runs.add(new int[]{start, row, col - start});
                            start = -1;
                        }
                    }
                }
            } catch (IOException e) {
                NpcAssembler.LOGGER.warn("Could not read {}", texture, e);
            }
            return runs;
        });
    }

    private static int alpha(NativeImage image, int x, int y) {
        return image.getPixelRGBA(x, y) >>> 24; // alpha is the top byte in either channel order
    }

    // Forgets the hole shape (resource reload).
    public static void clearHoleCache() {
        HOLE_INSIDE_RUNS.clear();
        SHADING.clear();
    }

    private static void drawValue(GuiGraphics graphics, Font font, ValueBlock<?> value, int x, int y, boolean selected, boolean shadow) {
        Theme theme = Theme.get();
        int w = value instanceof NotValue not ? EditorLayout.notOwnWidth(not) : EditorLayout.valueWidth(value);
        int h = EditorLayout.valueHeight(value);
        ResourceLocation skin = look(valueSkin(value), selected);
        if (shadow) {
            GuiUtil.withShadow(graphics, () -> drawValueSkin(graphics, skin, x, y, w, h));
        } else {
            drawValueSkin(graphics, skin, x, y, w, h);
        }
        if (value instanceof NotValue not) {
            // "not", then the Logic block snapped on its right (no hole)
            BlockEditor<Program> editor = BlockEditors.of(value);
            graphics.drawString(font, Component.translatable(not.prefixKey()), x + EditorLayout.padLeft(not),
                    y + EditorLayout.valueTextY(value), editor.textColor(theme), theme.blockTextShadow != 0);
            ValueBlock<?> child = not.input(NotValue.INPUT.key());
            if (child != null) {
                graphics.flush();
                drawValue(graphics, font, child, x + EditorLayout.notChildX(not), y, false, false);
            }
            return;
        }
        if (value instanceof InlineValue<?> calc && EditorLayout.hasInlineHoles(calc)) {
            // [prefix] [hole] (symbol [hole]...)
            graphics.flush();
            List<ExternalSetting<?>> holes = calc.holes();
            BlockEditor<Program> textEditor = BlockEditors.of(value);
            for (int i = 0; i < holes.size(); i++) {
                ExternalSetting<?> setting = holes.get(i);
                if (EditorLayout.isTextSlot(calc, setting)) {
                    // a setting that isn't external: its value as text
                    graphics.drawString(font, calc.inlineText(setting), x + EditorLayout.calcHoleX(calc, i),
                            y + EditorLayout.valueTextY(value), textEditor.textColor(theme), theme.blockTextShadow != 0);
                    continue;
                }
                drawFilledHole(graphics, font, calc, setting, x + EditorLayout.calcHoleX(calc, i),
                        y + EditorLayout.calcHoleY(calc, setting), EditorLayout.slotWidth(calc, setting));
            }
            BlockEditor<Program> editor = BlockEditors.of(value);
            int textY = y + EditorLayout.valueTextY(value);
            Component prefix = calc.prefix();
            if (prefix != null) {
                graphics.drawString(font, prefix, x + EditorLayout.padLeft(calc), textY,
                        editor.textColor(theme), theme.blockTextShadow != 0);
            }
            // the symbol between each two holes
            for (int i = 1; i < holes.size(); i++) {
                int symbolX = x + EditorLayout.calcHoleX(calc, i) - EditorLayout.CALC_GAP - EditorLayout.operatorWidth(calc, i);
                graphics.drawString(font, calc.symbolText(i), symbolX, textY, editor.textColor(theme), theme.blockTextShadow != 0);
            }
            return;
        }
        if (value instanceof SlotValue slot) {
            // the item in the slot, no text
            ItemStack icon = slot instanceof BlockValue ? BlockIcons.icon(slot.item.id) : slot.item.stack(registries());
            graphics.renderItem(icon, x + EditorLayout.SLOT_ITEM_X, y + EditorLayout.SLOT_ITEM_Y);
            return;
        }
        BlockEditor<Program> editor = BlockEditors.of(value);
        BlockEditor.ValueIcon icon = valueIcon(value);
        int textX = x + EditorLayout.valueTextX(value);
        int textY = y + EditorLayout.valueTextY(value);
        if (icon != null) {
            // the icon on the text's middle line, then the text
            int iy = textY + (8 - icon.height()) / 2;
            graphics.blit(icon.texture(), textX, iy, 0, 0, icon.width(), icon.height(), icon.width(), icon.height());
            textX += icon.width() + EditorLayout.VALUE_ICON_GAP;
        }
        graphics.drawString(font, valueText(value), textX, textY, editor.textColor(theme), theme.blockTextShadow != 0);
    }

    // A value block's skin over (x, y, w, h). Taller than the texture (a Calculation holding another one), the plain
    // rows above and below the side notches are repeated, so the notches keep their shape.
    private static void drawValueSkin(GuiGraphics graphics, ResourceLocation tex, int x, int y, int w, int h) {
        Slice slice = Slice.of(tex);
        int texH = slice.height;
        // the plain rows of the value textures: rows 2 and 13 of the round ones, 2 and 15 of Logic's pointy one
        int plainBottom = texH == EditorLayout.VALUE_H ? 13 : texH == EditorLayout.LOGIC_VALUE_H ? 15 : -1;
        if (h <= texH || plainBottom < 0) {
            GuiUtil.sliced(graphics, tex, x, y, w, h);
            return;
        }
        int texW = slice.width;
        int left = slice.left;
        int right = slice.right;
        int[][] rows = rows(texH, 2, plainBottom, h);
        for (int[] part : rows) {
            int py = y + part[0];
            graphics.blit(tex, x, py, left, part[3], 0, part[1], left, part[2], texW, texH);
            if (w > left + right) {
                graphics.blit(tex, x + left, py, w - left - right, part[3], left, part[1], 1, part[2], texW, texH);
            }
            graphics.blit(tex, x + w - right, py, right, part[3], texW - right, part[1], right, part[2], texW, texH);
        }
    }

    // The picture a value block shows instead of its text (see BlockEditor#valueIcon), or null.
    static BlockEditor.ValueIcon valueIcon(ValueBlock<?> value) {
        try {
            BlockEditor<Program> editor = BlockEditors.of(value);
            return editor.valueIcon(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static HolderLookup.Provider registries() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? HolderLookup.Provider.create(Stream.empty()) : minecraft.level.registryAccess();
    }

    // What a value block shows: its editor's summary (the value), or its name when the summary is empty.
    static String valueText(ValueBlock<?> value) {
        String text = summary(value, null);
        return text.isEmpty() ? Component.translatable(value.kind().translationKey()).getString() : text;
    }

    static String summary(Program block, NpcProgram program) {
        try {
            String summary = BlockEditors.of(block).summary(block, program);
            return summary == null ? "" : summary;
        } catch (RuntimeException e) {
            return e.toString();
        }
    }

    private static final Map<String, Dialog> DIALOGS = new HashMap<>();
    private static NpcProgram indexed;
    private static long indexedFrame = -1;
    private static long frame;
    private static boolean drawing;

    static void newFrame() {
        frame++;
        drawing = true;
    }

    static void endFrame() {
        drawing = false;
    }

    static Optional<Dialog> findDialog(NpcProgram program, String id) {
        if (id == null) {
            return Optional.empty();
        }
        if (!drawing) {
            for (Dialog dialog : program.dialogs()) {
                if (dialog.id.equals(id)) {
                    return Optional.of(dialog);
                }
            }
            return Optional.empty();
        }
        if (indexed != program || indexedFrame != frame) {
            DIALOGS.clear();
            for (Dialog dialog : program.dialogs()) {
                DIALOGS.putIfAbsent(dialog.id, dialog);
            }
            indexed = program;
            indexedFrame = frame;
        }
        return Optional.ofNullable(DIALOGS.get(id));
    }

    // The selected look (white outline) is made in game from the normal texture, see SelectedTextures.
    private static ResourceLocation look(ResourceLocation tex, boolean selected) {
        return !selected ? tex : blue ? SelectedTextures.blue(tex) : SelectedTextures.of(tex);
    }
}
