package net.to0pa.npc_assembler.client.impl.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiTexture;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.imgui.ImDrawList;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.impl.SelectedTextures;
import net.to0pa.npc_assembler.impl.block.BlockValue;
import net.to0pa.npc_assembler.impl.block.AppendixStart;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.GotoAppendix;
import net.to0pa.npc_assembler.impl.block.HeadBlock;
import net.to0pa.npc_assembler.impl.block.InlineValue;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.impl.block.SetVariable;
import net.to0pa.npc_assembler.impl.block.SlotValue;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

// Draws editor blocks onto an ImGui draw list. Blocks are drawn top to bottom, so a block's top hole shows the bump
// of the block above. Skins are sliced per their .png.mcmeta, keeping their uneven borders, with the holes cut out.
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

    // What of the blocks is drawn. Connected blocks draw all their SHADOWs first and then their BODYs, so no block
    // (or piece of one) casts its shadow on another of the same stack.
    enum Pass {
        ALL, SHADOW, BODY
    }

    /**
     * Transform mapping logical canvas/GUI coordinates to ImGui screen coordinates on a draw list.
     */
    record Canvas(ImDrawList drawList, float originX, float originY, float zoom, List<Cutout> cutouts, Pass pass) {
        static Canvas atZoom(ImDrawList drawList, float originX, float originY, float zoom) {
            return new Canvas(drawList, originX, originY, zoom, List.of(), Pass.ALL);
        }

        // skins and blitSub leave these rectangles out
        Canvas withCutouts(List<Cutout> cutouts) {
            return new Canvas(drawList, originX, originY, zoom, cutouts, pass);
        }

        Canvas withPass(Pass pass) {
            return new Canvas(drawList, originX, originY, zoom, cutouts, pass);
        }

        // The cutouts as ImGuiSprite.withCutouts takes them
        float[] screenCutouts() {
            float[] out = new float[cutouts.size() * 4];
            for (int i = 0; i < cutouts.size(); i++) {
                Cutout cutout = cutouts.get(i);
                out[i * 4] = sx(cutout.x0());
                out[i * 4 + 1] = sy(cutout.y0());
                out[i * 4 + 2] = sx(cutout.x1());
                out[i * 4 + 3] = sy(cutout.y1());
            }
            return out;
        }

        float pixel() {
            return zoom * ImGuiScaling.guiPixel();
        }

        float sx(float cx) {
            return originX + cx * pixel();
        }

        float sy(float cy) {
            return originY + cy * pixel();
        }

        void fill(float cx0, float cy0, float cx1, float cy1, int argb) {
            drawList.addRectFilled(sx(cx0), sy(cy0), sx(cx1), sy(cy1), NpcImGui.colorU32(argb));
        }

        void text(Component component, float cx, float cy, int rgb, boolean shadow) {
            ImGuiText text = ImGuiText.of(component).withColor(rgb & 0xFFFFFF).withZoom(zoom);
            // withColor takes RGB only: an ARGB color's alpha (like the theme's 50% black block subtext) is applied
            // here, while 0xRRGGBB colors (alpha byte 0) stay opaque
            int alpha = rgb >>> 24;
            if (alpha != 0 && alpha != 0xFF) {
                text = text.withAlpha(alpha / 255.0F);
            }
            if (shadow) {
                text = text.withShadow();
            }
            text.draw(drawList, sx(cx), sy(cy));
        }

        void text(String string, float cx, float cy, int rgb, boolean shadow) {
            if (!string.isEmpty()) {
                text(Component.literal(string), cx, cy, rgb, shadow);
            }
        }

        void blitSub(ImGuiTexture tex, int texW, int texH, float cx, float cy, float cw, float ch,
                     int u, int v, int uw, int vh, int tintU32) {
            if (cw <= 0.0F || ch <= 0.0F || texW <= 0 || texH <= 0) {
                return;
            }
            blitCut(tex, 0, cx, cy, cx + cw, cy + ch, (float) u / texW, (float) v / texH,
                    (float) (u + uw) / texW, (float) (v + vh) / texH, tintU32);
        }

        // Draws the quad minus the cutouts from index next on, splitting it around the first one it overlaps.
        private void blitCut(ImGuiTexture tex, int next, float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1, int tintU32) {
            if (x1 <= x0 || y1 <= y0) {
                return;
            }
            for (int i = next; i < cutouts.size(); i++) {
                Cutout hole = cutouts.get(i);
                if (hole.x0() >= x1 || hole.x1() <= x0 || hole.y0() >= y1 || hole.y1() <= y0) {
                    continue;
                }
                float du = (u1 - u0) / (x1 - x0);
                float dv = (v1 - v0) / (y1 - y0);
                float top = Math.max(y0, hole.y0());
                float bottom = Math.min(y1, hole.y1());
                float vTop = v0 + (top - y0) * dv;
                float vBottom = v0 + (bottom - y0) * dv;
                blitCut(tex, i + 1, x0, y0, x1, top, u0, v0, u1, vTop, tintU32);
                blitCut(tex, i + 1, x0, bottom, x1, y1, u0, vBottom, u1, v1, tintU32);
                blitCut(tex, i + 1, x0, top, Math.min(x1, hole.x0()), bottom,
                        u0, vTop, u0 + (Math.min(x1, hole.x0()) - x0) * du, vBottom, tintU32);
                blitCut(tex, i + 1, Math.max(x0, hole.x1()), top, x1, bottom,
                        u0 + (Math.max(x0, hole.x1()) - x0) * du, vTop, u1, vBottom, tintU32);
                return;
            }
            drawList.addImage(tex.textureId(), sx(x0), sy(y0), sx(x1), sy(y1), u0, v0, u1, v1, tintU32);
        }
    }

    // A see-through rectangle, in canvas coordinates.
    record Cutout(int x0, int y0, int x1, int y1) {
    }

    // A hole's look: its layers, the texture's size, and the columns kept on the left and right when it is
    // stretched wider (the column after the left ones is repeated).
    record HoleShape(ResourceLocation outline, ResourceLocation inside, ResourceLocation dark, ResourceLocation light,
                     int texW, int texH, int left, int right, int plainTop, int plainBottom) {
    }

    static final HoleShape ROUND_HOLE = new HoleShape(HOLE, HOLE_INSIDE, HOLE_DARK, HOLE_LIGHT,
            EditorLayout.HOLE_TEX_W, EditorLayout.HOLE_H, 5, 5, 2, 15);
    static final HoleShape POINTY_HOLE = new HoleShape(LOGIC_HOLE, LOGIC_HOLE_INSIDE, LOGIC_HOLE_DARK, LOGIC_HOLE_LIGHT,
            40, EditorLayout.LOGIC_HOLE_H, 6, 5, 3, 16);

    record SliceMeta(int width, int height, int left, int top, int right, int bottom,
                     int padLeft, int padTop, int padRight, int padBottom) {
    }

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

    private static final int PALETTE_HOLE_COLOR = 0xFFC6C6C6;
    // outline of a hole that doesn't take the dragged value block
    private static final int WRONG_COLOR = 0xFF3B3B;

    // true while palette previews are drawn: their holes are not see-through (there is no canvas behind them)
    private static boolean palette;
    // the empty output of a palette preview with outputs
    private static final int PREVIEW_BODY_H = 6;
    private static final int APPENDIX_ARROW_W = 4;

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
    static void drawPreview(Canvas canvas, Program block, int w) {
        if (canvas.pass() == Pass.ALL) {
            drawPreview(canvas.withPass(Pass.SHADOW), block, w);
            drawPreview(canvas.withPass(Pass.BODY), block, w);
            return;
        }
        palette = true;
        try {
            if (block instanceof ValueBlock<?> value) {
                drawValue(canvas, value, 0, 0, Selection.NONE, true);
                return;
            }
            Font font = Minecraft.getInstance().font;
            Theme theme = Theme.get();
            ResourceLocation[] shape = BlockEditors.shape(block.kind());
            int header = EditorLayout.headerHeight(block);
            int overlap = EditorLayout.OVERLAP;
            int h = previewHeight(block);
            int barH = EditorLayout.barHeight(block, 0);
            drawSprite(canvas, shape[0], Selection.NONE, 0, 0, w, header + overlap, true);
            if (EditorLayout.titleless(block)) {
                drawBarBottom(canvas, shape[3], Selection.NONE, 0, 0, w, header + overlap);
            }
            drawSprite(canvas, shape[1], Selection.NONE, 0, header, EditorLayout.ARM_W, h - header - EditorLayout.FOOTER_H, true);
            drawSprite(canvas, shape[2], Selection.NONE, 0, h - EditorLayout.FOOTER_H, w, EditorLayout.FOOTER_H + overlap, true);
            if (barH > 0) {
                drawSprite(canvas, shape[3], Selection.NONE, 0, header, w, barH + overlap, true);
            }
            if (canvas.pass() == Pass.SHADOW) {
                return;
            }
            List<List<ExternalSetting<?>>> barLines = block.externalLines(0);
            if (barLines.isEmpty()) {
                canvas.text(font.plainSubstrByWidth(block.branchLabel(0).getString(), w - 14),
                        EditorLayout.BAR_TEXT_X, EditorLayout.barTextTop(block, 0, 0, header), theme.blockText, false);
            } else {
                drawLineList(canvas, block, barLines, EditorLayout.BAR_TEXT_X,
                        EditorLayout.barHoleColumn(block, 0), EditorLayout.barLinesTop(block, 0, 0, header), theme.blockText, false);
            }
            if (EditorLayout.titleless(block)) {
                return;
            }
            BlockEditor<Program> editor = BlockEditors.of(block);
            String title = Component.translatable(block.kind().translationKey()).getString();
            canvas.text(font.plainSubstrByWidth(title, w - 10), 6, EditorLayout.TEXT_Y,
                    editor.textColor(theme), theme.blockTextShadow != 0);
        } finally {
            palette = false;
        }
    }

    static void drawSprite(Canvas canvas, ResourceLocation baseTex, Selection selection, int x, int y, int w, int h, boolean shadow) {
        drawSprite(canvas, baseTex, selection, x, y, w, h, shadow, 0xFFFFFF);
    }

    // Draws a block sprite with its .mcmeta scaling, selection outline override, tint and optional drop shadow.
    static void drawSprite(Canvas canvas, ResourceLocation baseTex, Selection selection, int x, int y, int w, int h,
                           boolean shadow, int rgb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        ImGuiSprite sprite = ImGuiSprite.ofTexture(baseTex)
                .withTexture(ImGuiTextures.of(look(baseTex, selection)))
                .withPixelSize(canvas.pixel())
                .withCroppedBorders()
                .withCutouts(canvas.screenCutouts());
        float width = w * canvas.pixel();
        float height = h * canvas.pixel();
        if (shadow && canvas.pass() != Pass.BODY) {
            Theme theme = Theme.get();
            int offset = theme.uiShadowOffset;
            int shadowAlpha = theme.uiShadow >>> 24 & 0xFF;
            if (offset != 0 && shadowAlpha > 0) {
                // Shadows don't add up where pieces or blocks overlap: what an earlier shadow of this frame already
                // covers is left out of this one, so the overlap keeps the shadow's own opacity.
                float sx = canvas.sx(x + offset);
                float sy = canvas.sy(y + offset);
                float[] own = canvas.screenCutouts();
                float[] cut = new float[own.length + shadowRects.size() * 4];
                System.arraycopy(own, 0, cut, 0, own.length);
                for (int i = 0; i < shadowRects.size(); i++) {
                    System.arraycopy(shadowRects.get(i), 0, cut, own.length + i * 4, 4);
                }
                sprite.withCutouts(cut)
                        .withColor(theme.uiShadow & 0xFFFFFF)
                        .withAlpha(shadowAlpha / 255.0F)
                        .draw(canvas.drawList(), sx, sy, width, height);
                shadowRects.add(new float[]{sx, sy, sx + width, sy + height});
            }
        }
        if (canvas.pass() == Pass.SHADOW) {
            return;
        }
        sprite.withColor(rgb).draw(canvas.drawList(), canvas.sx(x), canvas.sy(y), width, height);
    }

    // The bottom band of the output bar piece (with its bump into the output), over the bottom of a header piece
    // drawn h tall at y: for a block whose first output's bar is its header (Condition), so it has the bump too.
    private static void drawBarBottom(Canvas canvas, ResourceLocation baseTex, Selection selection, int x, int y, int w, int h) {
        SliceMeta slice = sliceMeta(baseTex);
        int tw = slice.width;
        int th = slice.height;
        int band = slice.bottom;
        int left = slice.left;
        int right = slice.right;
        if (band <= 0 || tw <= 0 || th <= 0) {
            return;
        }
        int top = y + h + slice.padBottom - band;
        ImGuiTexture tex = ImGuiTextures.of(look(baseTex, selection));
        Theme theme = Theme.get();
        int offset = theme.uiShadowOffset;
        int shadowAlpha = theme.uiShadow >>> 24 & 0xFF;
        if (canvas.pass() != Pass.BODY && offset != 0 && shadowAlpha > 0) {
            int shadowTint = NpcImGui.colorU32(theme.uiShadow);
            blitBarBand(canvas, tex, tw, th, x + offset, top + offset, w, left, right, band, shadowTint);
        }
        if (canvas.pass() != Pass.SHADOW) {
            blitBarBand(canvas, tex, tw, th, x, top, w, left, right, band, 0xFFFFFFFF);
        }
    }

    private static void blitBarBand(Canvas canvas, ImGuiTexture tex, int tw, int th,
                                    int x, int top, int w, int left, int right, int band, int tint) {
        canvas.blitSub(tex, tw, th, x, top, left, band, 0, th - band, left, band, tint);
        if (w > left + right) {
            canvas.blitSub(tex, tw, th, x + left, top, w - left - right, band, left, th - band, 1, band, tint);
        }
        canvas.blitSub(tex, tw, th, x + w - right, top, right, band, tw - right, th - band, right, band, tint);
    }

    enum Selection {
        NONE,
        SELECTED,
        MULTI
    }

    static void drawHat(Canvas canvas, NpcProgram program, int x, int y, Selection selection, String titleKey) {
        Font font = Minecraft.getInstance().font;
        Theme theme = Theme.get();
        drawSprite(canvas, BASE, selection, x, y, EditorLayout.BLOCK_W, EditorLayout.hatHeight + EditorLayout.OVERLAP, true);
        if (canvas.pass() == Pass.SHADOW) {
            return;
        }
        canvas.text(Component.translatable(titleKey), x + 6, y + 6, theme.blockText, theme.blockTextShadow != 0);
        canvas.fill(x + 6, y + 18, x + 14, y + 26, 0xFF000000);
        canvas.fill(x + 7, y + 19, x + 13, y + 25, 0xFF000000 | program.info.nameColor);
        canvas.text(font.plainSubstrByWidth(program.info.name, EditorLayout.BLOCK_W - 24), x + 18, y + 18,
                theme.blockText, theme.blockTextShadow != 0);
        if (EditorLayout.hatHeight == EditorLayout.NPC_HAT_H) {
            // what starts the chat
            canvas.text(font.plainSubstrByWidth(TriggerEditors.summary(program.info.trigger), EditorLayout.BLOCK_W - 12),
                    x + 6, y + 30, theme.blockSubtext, false);
        }
    }

    static void drawStack(Canvas canvas, List<Program> stack, int x, int y, NpcProgram program) {
        if (canvas.pass() == Pass.ALL) {
            drawStack(canvas.withPass(Pass.SHADOW), stack, x, y, program);
            drawStack(canvas.withPass(Pass.BODY), stack, x, y, program);
            return;
        }
        for (Program block : stack) {
            drawBlock(canvas, block, x, y, program, Selection.NONE);
            if (block.branchCount() > 0) {
                int cy = y + EditorLayout.headerHeight(block);
                for (int branch = 0; branch < block.branchCount(); branch++) {
                    cy += EditorLayout.answerTop(branch) + EditorLayout.barHeight(block, branch);
                    drawStack(canvas, block.branch(branch), x + EditorLayout.BODY_INDENT, cy, program);
                    cy += EditorLayout.bodyHeight(block.branch(branch));
                }
            }
            y += EditorLayout.height(block);
        }
    }

    static void drawBlock(Canvas canvas, Program block, int x, int y, NpcProgram program, Selection selection) {
        Theme theme = Theme.get();
        if (block instanceof ValueBlock<?> value) {
            drawValue(canvas, value, x, y, selection, true);
            return;
        }
        Font font = Minecraft.getInstance().font;
        int w = EditorLayout.width(block);
        int h = EditorLayout.height(block);
        ResourceLocation skin = skin(block.kind());
        Canvas cut = canvas.withCutouts(cutouts(block, x, y));
        if (block.branchCount() > 0) {
            ResourceLocation[] shape = BlockEditors.shape(block.kind());
            int overlap = EditorLayout.OVERLAP;
            int header = EditorLayout.headerHeight(block);
            drawSprite(cut, shape[0], selection, x, y, w, header + overlap, true);
            if (EditorLayout.titleless(block)) {
                drawBarBottom(cut, shape[3], selection, x, y, w, header + overlap);
            }
            drawSprite(cut, shape[1], selection, x, y + header, EditorLayout.ARM_W,
                    h - header - EditorLayout.FOOTER_H, true);
            drawSprite(cut, shape[2], selection, x, y + h - EditorLayout.FOOTER_H, w, EditorLayout.FOOTER_H + overlap, true);
            int cy = y + header;
            for (int branch = 0; branch < block.branchCount(); branch++) {
                cy += EditorLayout.answerTop(branch);
                int barH = EditorLayout.barHeight(block, branch);
                if (barH > 0) {
                    drawSprite(cut, shape[3], selection, x, cy, w, barH + overlap, true);
                }
                if (canvas.pass() == Pass.SHADOW) {
                    cy += barH + EditorLayout.bodyHeight(block.branch(branch));
                    continue;
                }
                List<List<ExternalSetting<?>>> barLines = block.externalLines(branch);
                if (barLines.isEmpty()) {
                    String text = block.branchLabel(branch).getString();
                    canvas.text(font.plainSubstrByWidth(text, w - 14), x + EditorLayout.BAR_TEXT_X,
                            EditorLayout.barTextTop(block, branch, y, cy), theme.blockText, false);
                } else {
                    drawLineList(canvas, block, barLines, x + EditorLayout.BAR_TEXT_X,
                            x + EditorLayout.barHoleColumn(block, branch), EditorLayout.barLinesTop(block, branch, y, cy),
                            theme.blockText, false);
                }
                cy += barH + EditorLayout.bodyHeight(block.branch(branch));
            }
        } else {
            // the arrow of Execute appendix sticks out of the block
            int arrow = block instanceof GotoAppendix ? APPENDIX_ARROW_W : 0;
            drawSprite(cut, skin, selection, x, y, w + arrow, h + EditorLayout.OVERLAP, true);
        }
        if (canvas.pass() == Pass.SHADOW) {
            return;
        }
        if (EditorLayout.titleless(block)) {
            return; // its first output's bar is its top row
        }
        String title = Component.translatable(block.kind().translationKey()).getString();
        int titleW = font.width(title);
        BlockEditor<Program> editor = BlockEditors.of(block);
        if (block instanceof HeadBlock) {
            // like the NPC block: the name, and under it what starts the chat or the appendix's name
            int titleY = block instanceof AppendixStart ? y + 8 : y + 6; // under the notch of its top edge
            canvas.text(title, x + 6, titleY, editor.textColor(theme), theme.blockTextShadow != 0);
            canvas.text(font.plainSubstrByWidth(summary(block, program), w - 12), x + 6, y + 18,
                    editor.summaryColor(theme), false);
            return;
        }
        canvas.text(title, x + 6, y + EditorLayout.TEXT_Y, editor.textColor(theme), theme.blockTextShadow != 0);
        // the summary repeats the settings, so it is hidden once a setting is external (its value is on the block)
        // (Set variable: its value hole is always there, so its name shows unless the name is external too)
        boolean hidden = block instanceof SetVariable set ? set.hasExternalName() : block.hasExternal();
        String summary = hidden ? "" : summary(block, program);
        boolean warn;
        try {
            warn = editor.warning(block, program);
        } catch (RuntimeException e) {
            warn = true;
        }
        canvas.text(font.plainSubstrByWidth(summary, w - titleW - 18), x + titleW + 12, y + EditorLayout.TEXT_Y,
                warn ? theme.colorWarning : editor.summaryColor(theme), false);
        drawLines(canvas, block, x, y, editor.textColor(theme));
    }

    // The external settings' lines: the line's name, then its holes. A value block sits on its hole, whose
    // outline it overlaps (the hole's shading still shows around it).
    private static void drawLines(Canvas canvas, Program block, int x, int y, int color) {
        List<List<ExternalSetting<?>>> lines = block.externalLines();
        if (!lines.isEmpty()) {
            drawLineList(canvas, block, lines, x + EditorLayout.LINE_TEXT_X, x + EditorLayout.holeColumn(block),
                    y + EditorLayout.linesTop(), color, Theme.get().blockTextShadow != 0);
        }
    }

    // Lines of holes: each line's name at textX, its holes from column, the first line at top, each next one below.
    private static void drawLineList(Canvas canvas, Program block, List<List<ExternalSetting<?>>> lines,
                                     int textX, int column, int top, int color, boolean shadow) {
        int nextY = top;
        for (List<ExternalSetting<?>> line : lines) {
            canvas.text(EditorLayout.lineLabel(line), textX, nextY + EditorLayout.labelTop(block, line), color, shadow);
            nextY += EditorLayout.lineHeight(block, line);
        }
        forEachLineHole(block, lines, column, top, (setting, holeX, holeY, w) ->
                drawFilledHole(canvas, block, setting, holeX, holeY, w));
    }

    private interface HoleSink {
        void accept(ExternalSetting<?> setting, int x, int y, int w);
    }

    private static void forEachLineHole(Program block, List<List<ExternalSetting<?>>> lines, int column, int top, HoleSink sink) {
        int lineY = top;
        for (List<ExternalSetting<?>> line : lines) {
            int holeX = column;
            for (ExternalSetting<?> setting : line) {
                int w = EditorLayout.slotWidth(block, setting);
                sink.accept(setting, holeX, lineY + EditorLayout.holeTop(block, line, setting), w);
                holeX += w + EditorLayout.SLOT_GAP;
            }
            lineY += EditorLayout.lineHeight(block, line);
        }
    }

    // The see-through parts of the block at (x, y): its holes, and those of the value blocks in them.
    private static List<Cutout> cutouts(Program block, int x, int y) {
        if (palette) {
            return List.of();
        }
        List<Cutout> out = new ArrayList<>();
        addCutouts(out, block, x, y);
        return out;
    }

    private static void addCutouts(List<Cutout> out, Program block, int x, int y) {
        HoleSink sink = (setting, holeX, holeY, w) -> {
            addHole(out, holeShape(EditorLayout.holeType(block, setting)), holeX, holeY, w,
                    EditorLayout.holeHeight(block, setting));
            ValueBlock<?> value = block.input(setting.key());
            if (value != null) {
                addCutouts(out, value, holeX, holeY + 1);
            }
        };
        if (block instanceof NotValue not) {
            ValueBlock<?> child = not.input(NotValue.INPUT.key());
            if (child != null) {
                addCutouts(out, child, x + EditorLayout.notChildX(not), y);
            }
            return;
        }
        if (block instanceof InlineValue<?> calc && EditorLayout.hasInlineHoles(calc)) {
            List<ExternalSetting<?>> holes = calc.holes();
            for (int i = 0; i < holes.size(); i++) {
                ExternalSetting<?> setting = holes.get(i);
                if (!EditorLayout.isTextSlot(calc, setting)) {
                    sink.accept(setting, x + EditorLayout.calcHoleX(calc, i), y + EditorLayout.calcHoleY(calc, setting),
                            EditorLayout.slotWidth(calc, setting));
                }
            }
            return;
        }
        if (block instanceof ValueBlock<?>) {
            return;
        }
        int cy = y + EditorLayout.headerHeight(block);
        for (int branch = 0; branch < block.branchCount(); branch++) {
            cy += EditorLayout.answerTop(branch);
            forEachLineHole(block, block.externalLines(branch), x + EditorLayout.barHoleColumn(block, branch),
                    EditorLayout.barLinesTop(block, branch, y, cy), sink);
            cy += EditorLayout.barHeight(block, branch) + EditorLayout.bodyHeight(block.branch(branch));
        }
        forEachLineHole(block, block.externalLines(), x + EditorLayout.holeColumn(block), y + EditorLayout.linesTop(), sink);
    }

    // The inside of a hole w by h at (x, y), as rectangles.
    private static void addHole(List<Cutout> out, HoleShape shape, int x, int y, int w, int h) {
        int stretch = w - shape.texW();
        int[][] rows = holeRows(shape, h);
        for (int[] run : holeInside(shape.inside())) {
            for (int[] part : rows) {
                if (run[1] < part[1] || run[1] >= part[1] + part[2]) {
                    continue;
                }
                boolean copied = part[2] == part[3];
                int first = y + part[0] + (copied ? run[1] - part[1] : 0);
                int count = copied ? 1 : part[3];
                out.add(new Cutout(x + run[0], first, x + run[0] + run[2] + stretch, first + count));
            }
        }
    }

    // A setting's hole at (x, y), and the value block in it if any.
    private static void drawFilledHole(Canvas canvas, Program block, ExternalSetting<?> setting, int x, int y, int w) {
        drawHole(canvas, block, EditorLayout.holeType(block, setting), x, y, w, EditorLayout.holeHeight(block, setting), false, false);
        ValueBlock<?> value = block.input(setting.key());
        if (value != null) {
            // no drop shadow in a hole: it would cover the hole's shading
            drawValue(canvas, value, x, y + 1, Selection.NONE, false);
        }
    }

    // A hole w wide for values of type: its shading and outline (the block is cut out inside it, see cutouts).
    // highlighted = a value block is about to drop in. wrong: a dragged value block that doesn't fit is near (red outline).
    static void drawHole(Canvas canvas, Program owner, ValueType<?> type, int x, int y, int w, int h, boolean highlighted,
                         boolean wrong) {
        HoleShape shape = holeShape(type);
        int stretch = w - shape.texW();
        int[][] rows = holeRows(shape, h);
        if (palette) {
            // no canvas behind the palette, and no cast shadow
            List<Cutout> inside = new ArrayList<>();
            addHole(inside, shape, x, y, w, h);
            for (Cutout part : inside) {
                canvas.fill(part.x0(), part.y0(), part.x1(), part.y1(), PALETTE_HOLE_COLOR);
            }
        } else {
            drawHoleShadow(canvas, shape, x, y, w, h, rows, stretch);
        }
        int[] shading = shading(skin(owner.kind()));
        blitHole(canvas, shape, shape.dark(), x, y, w, rows, shading[0]);
        blitHole(canvas, shape, shape.light(), x, y, w, rows, shading[1]);
        // the red outline: the white one tinted
        Selection outline = highlighted || wrong ? Selection.SELECTED : Selection.NONE;
        blitHole(canvas, shape, look(shape.outline(), outline), x, y, w, rows, wrong ? WRONG_COLOR : 0xFFFFFF);
    }

    // The shadow the block casts into its hole (the theme's block shadow, offset like the blocks' own): the inside
    // pixels whose spot offset up-left lies outside the inside (on the block's body) are shaded.
    private static void drawHoleShadow(Canvas canvas, HoleShape shape, int x, int y, int w, int h, int[][] rows, int stretch) {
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
                    canvas.fill(x + start, y + row, x + col, y + row + 1, color);
                    start = -1;
                }
            }
        }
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
    private static void blitHole(Canvas canvas, HoleShape shape, ResourceLocation texId, int x, int y, int w, int[][] rows, int rgb) {
        int texW = shape.texW();
        int texH = shape.texH();
        int left = shape.left();
        int right = shape.right();
        ImGuiTexture tex = ImGuiTextures.of(texId);
        int tint = NpcImGui.colorU32(rgb, 1.0F);
        for (int[] part : rows) {
            int py = y + part[0];
            canvas.blitSub(tex, texW, texH, x, py, left, part[3], 0, part[1], left, part[2], tint);
            if (w > left + right) {
                canvas.blitSub(tex, texW, texH, x + left, py, w - left - right, part[3], left, part[1], 1, part[2], tint);
            }
            canvas.blitSub(tex, texW, texH, x + w - right, py, right, part[3], texW - right, part[1], right, part[2], tint);
        }
    }

    private static final Map<ResourceLocation, int[]> SHADING = new HashMap<>();
    private static final Map<ResourceLocation, SliceMeta> SLICE_META = new HashMap<>();
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int PNG_HEADER_BYTES = 24;
    private static final int PNG_IHDR_TYPE = 'I' << 24 | 'H' << 16 | 'D' << 8 | 'R';
    private static final int FALLBACK_TEXTURE_SIZE = 16;

    // Reads nine-slice borders and bottom padding from a texture's .mcmeta (for drawBarBottom and tall value blocks).
    static SliceMeta sliceMeta(ResourceLocation tex) {
        return SLICE_META.computeIfAbsent(tex, id -> readSliceMeta(Minecraft.getInstance().getResourceManager(), id));
    }

    static SliceMeta readSliceMeta(ResourceManager resources, ResourceLocation id) {
        int width = 0;
        int height = 0;
        int[] border = new int[4];
        int[] padding = new int[4];
        ResourceLocation metaId = id.withPath(id.getPath() + ".mcmeta");
        Optional<Resource> res = resources.getResource(metaId);
        if (res.isPresent()) {
            try (InputStream in = res.get().open();
                 InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.has("gui") && root.get("gui").isJsonObject()) {
                    JsonObject gui = root.getAsJsonObject("gui");
                    if (gui.has("scaling") && gui.get("scaling").isJsonObject()) {
                        JsonObject scaling = gui.getAsJsonObject("scaling");
                        if (scaling.has("width")) {
                            width = scaling.get("width").getAsInt();
                        }
                        if (scaling.has("height")) {
                            height = scaling.get("height").getAsInt();
                        }
                        if (scaling.has("border")) {
                            border = sides(scaling.get("border"));
                        }
                    }
                }
                if (root.has("assembler_core") && root.get("assembler_core").isJsonObject()) {
                    JsonObject ma = root.getAsJsonObject("assembler_core");
                    if (ma.has("padding")) {
                        padding = sides(ma.get("padding"));
                    }
                }
            } catch (IOException | RuntimeException e) {
                NpcAssembler.LOGGER.warn("Could not read slice metadata of {}", id, e);
            }
        }
        if (width <= 0 || height <= 0) {
            int[] size = readTextureSize(resources, id);
            if (width <= 0) width = size[0];
            if (height <= 0) height = size[1];
        }
        return new SliceMeta(Math.max(1, width), Math.max(1, height), border[0], border[1], border[2], border[3],
                padding[0], padding[1], padding[2], padding[3]);
    }

    // {left, top, right, bottom} from a number for all sides or an object with a number per side.
    private static int[] sides(JsonElement element) {
        if (element.isJsonPrimitive()) {
            int all = element.getAsInt();
            return new int[]{all, all, all, all};
        }
        JsonObject object = element.getAsJsonObject();
        int[] out = new int[4];
        String[] names = {"left", "top", "right", "bottom"};
        for (int i = 0; i < out.length; i++) {
            if (object.has(names[i])) {
                out[i] = object.get(names[i]).getAsInt();
            }
        }
        return out;
    }

    private static int[] readTextureSize(ResourceManager resources, ResourceLocation texture) {
        Optional<Resource> resource = resources.getResource(texture);
        if (resource.isEmpty()) {
            return new int[]{FALLBACK_TEXTURE_SIZE, FALLBACK_TEXTURE_SIZE};
        }
        try (InputStream in = resource.get().open()) {
            byte[] header = in.readNBytes(PNG_HEADER_BYTES);
            if (header.length == PNG_HEADER_BYTES
                    && Arrays.equals(header, 0, PNG_SIGNATURE.length, PNG_SIGNATURE, 0, PNG_SIGNATURE.length)) {
                ByteBuffer buffer = ByteBuffer.wrap(header, 12, 12);
                if (buffer.getInt() == PNG_IHDR_TYPE) {
                    int width = buffer.getInt();
                    int height = buffer.getInt();
                    if (width > 0 && height > 0) {
                        return new int[]{width, height};
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read PNG header of {}", texture, e);
        }
        try (InputStream in = resource.get().open();
             NativeImage image = NativeImage.read(in)) {
            return new int[]{image.getWidth(), image.getHeight()};
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read dimensions of {}", texture, e);
            return new int[]{FALLBACK_TEXTURE_SIZE, FALLBACK_TEXTURE_SIZE};
        }
    }

    // {dark, light} shading colors (0xRRGGBB) of a block skin: of its opaque colors other than black, the most
    // used is the fill; of the next two, the darker is the shade and the lighter the highlight.
    private static int[] shading(ResourceLocation skin) {
        return SHADING.computeIfAbsent(skin, texture -> readShading(Minecraft.getInstance().getResourceManager(), texture));
    }

    static int[] readShading(ResourceManager resources, ResourceLocation texture) {
        int[] fallback = {0xE59B10, 0xFBF7B7};
        try (InputStream in = resources.open(texture);
             NativeImage image = NativeImage.read(in)) {
            Map<Integer, Integer> counts = new HashMap<>();
            for (int py = 0; py < image.getHeight(); py++) {
                for (int px = 0; px < image.getWidth(); px++) {
                    int color = image.getPixelRGBA(px, py);
                    //? if >=26.1 {
                    /*int rgb = color & 0xFFFFFF;
                    *///?} else {
                    int rgb = (color & 0xFF) << 16 | (color >> 8 & 0xFF) << 8 | (color >> 16 & 0xFF); // ABGR
                    //?}
                    if (color >>> 24 == 255 && rgb != 0) {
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
    }

    private static int luminance(int rgb) {
        return (rgb >> 16 & 0xFF) * 299 + (rgb >> 8 & 0xFF) * 587 + (rgb & 0xFF) * 114;
    }

    private static final Map<ResourceLocation, List<int[]>> HOLE_INSIDE_RUNS = new HashMap<>();

    // The inside of a hole, from its mask (value_hole_inside.png): one {x, y, length} run per opaque stretch of a row.
    private static List<int[]> holeInside(ResourceLocation mask) {
        return HOLE_INSIDE_RUNS.computeIfAbsent(mask, texture -> readHoleInside(Minecraft.getInstance().getResourceManager(), texture));
    }

    static List<int[]> readHoleInside(ResourceManager resources, ResourceLocation texture) {
        List<int[]> runs = new ArrayList<>();
        try (InputStream in = resources.open(texture);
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
    }

    private static int alpha(NativeImage image, int x, int y) {
        return image.getPixelRGBA(x, y) >>> 24; // alpha is the top byte in either channel order
    }

    // Replaces cached texture metadata and hole shapes from a background resource reload prepare step.
    static void applyPreloaded(Map<ResourceLocation, List<int[]>> holes,
                               Map<ResourceLocation, int[]> shading,
                               Map<ResourceLocation, SliceMeta> slices) {
        HOLE_INSIDE_RUNS.clear();
        HOLE_INSIDE_RUNS.putAll(holes);
        SHADING.clear();
        SHADING.putAll(shading);
        SLICE_META.clear();
        SLICE_META.putAll(slices);
    }

    static void ensureSliceMeta(ResourceManager resources, ResourceLocation texture) {
        SLICE_META.computeIfAbsent(texture, id -> readSliceMeta(resources, id));
    }

    // Forgets cached texture metadata and hole shapes (resource reload).
    public static void clearHoleCache() {
        HOLE_INSIDE_RUNS.clear();
        SHADING.clear();
        SLICE_META.clear();
    }

    private static void drawValue(Canvas canvas, ValueBlock<?> value, int x, int y, Selection selection, boolean shadow) {
        Theme theme = Theme.get();
        int w = value instanceof NotValue not ? EditorLayout.notOwnWidth(not) : EditorLayout.valueWidth(value);
        int h = EditorLayout.valueHeight(value);
        ResourceLocation baseSkin = valueSkin(value);
        drawValueSkin(canvas.withCutouts(cutouts(value, x, y)), baseSkin, selection, x, y, w, h, shadow);
        if (canvas.pass() == Pass.SHADOW) {
            return;
        }
        if (value instanceof NotValue not) {
            // "not", then the Logic block snapped on its right (no hole)
            BlockEditor<Program> editor = BlockEditors.of(value);
            canvas.text(Component.translatable(not.prefixKey()), x + EditorLayout.padLeft(not),
                    y + EditorLayout.valueTextY(value), editor.textColor(theme), theme.blockTextShadow != 0);
            ValueBlock<?> child = not.input(NotValue.INPUT.key());
            if (child != null) {
                drawValue(canvas, child, x + EditorLayout.notChildX(not), y, Selection.NONE, false);
            }
            return;
        }
        if (value instanceof InlineValue<?> calc && EditorLayout.hasInlineHoles(calc)) {
            // [prefix] [hole] (symbol [hole]...)
            List<ExternalSetting<?>> holes = calc.holes();
            BlockEditor<Program> editor = BlockEditors.of(value);
            int textY = y + EditorLayout.valueTextY(value);
            for (int i = 0; i < holes.size(); i++) {
                ExternalSetting<?> setting = holes.get(i);
                int holeX = x + EditorLayout.calcHoleX(calc, i);
                if (EditorLayout.isTextSlot(calc, setting)) {
                    String inline = calc.inlineText(setting);
                    if (inline != null) {
                        canvas.text(inline, holeX, textY, editor.textColor(theme), theme.blockTextShadow != 0);
                    }
                    continue;
                }
                drawFilledHole(canvas, calc, setting, holeX,
                        y + EditorLayout.calcHoleY(calc, setting), EditorLayout.slotWidth(calc, setting));
            }
            Component prefix = calc.prefix();
            if (prefix != null) {
                canvas.text(prefix, x + EditorLayout.padLeft(calc), textY,
                        editor.textColor(theme), theme.blockTextShadow != 0);
            }
            // the symbol between each two holes
            for (int i = 1; i < holes.size(); i++) {
                int symbolX = x + EditorLayout.calcHoleX(calc, i) - EditorLayout.CALC_GAP - EditorLayout.operatorWidth(calc, i);
                canvas.text(calc.symbolText(i), symbolX, textY, editor.textColor(theme), theme.blockTextShadow != 0);
            }
            return;
        }
        if (value instanceof SlotValue slot) {
            // the item in the slot, no text
            ItemStack icon = slot instanceof BlockValue ? BlockIcons.icon(slot.item.id) : slot.item.stack(registries());
            if (!icon.isEmpty()) {
                ImGuiItems.draw(canvas.drawList(), icon,
                        canvas.sx(x + EditorLayout.SLOT_ITEM_X), canvas.sy(y + EditorLayout.SLOT_ITEM_Y),
                        16.0F * canvas.pixel());
            }
            return;
        }
        BlockEditor<Program> editor = BlockEditors.of(value);
        Optional<BlockEditor.ValueIcon> icon = valueIcon(value);
        int textX = x + EditorLayout.valueTextX(value);
        int textY = y + EditorLayout.valueTextY(value);
        if (icon.isPresent()) {
            // the icon on the text's middle line, then the text
            BlockEditor.ValueIcon valueIcon = icon.get();
            int iy = textY + (8 - valueIcon.height()) / 2;
            ImGuiTextures.of(valueIcon.texture()).draw(canvas.drawList(),
                    canvas.sx(textX), canvas.sy(iy),
                    valueIcon.width() * canvas.pixel(), valueIcon.height() * canvas.pixel());
            textX += valueIcon.width() + EditorLayout.VALUE_ICON_GAP;
        }
        canvas.text(valueText(value), textX, textY, editor.textColor(theme), theme.blockTextShadow != 0);
    }

    // A value block's skin over (x, y, w, h). Taller than the texture (a Calculation holding another one), the plain
    // rows above and below the side notches are repeated, so the notches keep their shape.
    private static void drawValueSkin(Canvas canvas, ResourceLocation baseTex, Selection selection,
                                      int x, int y, int w, int h, boolean shadow) {
        SliceMeta slice = sliceMeta(baseTex);
        int texH = slice.height;
        // the plain rows of the value textures: rows 2 and 13 of the round ones, 2 and 15 of Logic's pointy one
        int plainBottom = texH == EditorLayout.VALUE_H ? 13 : texH == EditorLayout.LOGIC_VALUE_H ? 15 : -1;
        if (h <= texH || plainBottom < 0) {
            drawSprite(canvas, baseTex, selection, x, y, w, h, shadow);
            return;
        }
        int texW = slice.width;
        int left = slice.left;
        int right = slice.right;
        int[][] rows = rows(texH, 2, plainBottom, h);
        ImGuiTexture tex = ImGuiTextures.of(look(baseTex, selection));
        if (shadow && canvas.pass() != Pass.BODY) {
            Theme theme = Theme.get();
            int offset = theme.uiShadowOffset;
            int shadowAlpha = theme.uiShadow >>> 24 & 0xFF;
            if (offset != 0 && shadowAlpha > 0) {
                blitValueRows(canvas, tex, texW, texH, x + offset, y + offset, w, left, right, rows, NpcImGui.colorU32(theme.uiShadow));
            }
        }
        if (canvas.pass() != Pass.SHADOW) {
            blitValueRows(canvas, tex, texW, texH, x, y, w, left, right, rows, 0xFFFFFFFF);
        }
    }

    private static void blitValueRows(Canvas canvas, ImGuiTexture tex, int texW, int texH,
                                      int x, int y, int w, int left, int right, int[][] rows, int tint) {
        for (int[] part : rows) {
            int py = y + part[0];
            canvas.blitSub(tex, texW, texH, x, py, left, part[3], 0, part[1], left, part[2], tint);
            if (w > left + right) {
                canvas.blitSub(tex, texW, texH, x + left, py, w - left - right, part[3], left, part[1], 1, part[2], tint);
            }
            canvas.blitSub(tex, texW, texH, x + w - right, py, right, part[3], texW - right, part[1], right, part[2], tint);
        }
    }

    // The picture a value block shows instead of its text (see BlockEditor#valueIcon), if any.
    static Optional<BlockEditor.ValueIcon> valueIcon(ValueBlock<?> value) {
        try {
            BlockEditor<Program> editor = BlockEditors.of(value);
            return Optional.ofNullable(editor.valueIcon(value));
        } catch (RuntimeException e) {
            return Optional.empty();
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

    // The screen rectangles the shadows of this frame covered so far, see drawSprite
    private static final List<float[]> shadowRects = new ArrayList<>();

    static void newFrame() {
        shadowRects.clear();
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

    // The selected look (white or blue outline) is made in game from the normal texture, see SelectedTextures.
    private static ResourceLocation look(ResourceLocation tex, Selection selection) {
        return switch (selection) {
            case NONE -> tex;
            case SELECTED -> SelectedTextures.of(tex);
            case MULTI -> SelectedTextures.blue(tex);
        };
    }
}
