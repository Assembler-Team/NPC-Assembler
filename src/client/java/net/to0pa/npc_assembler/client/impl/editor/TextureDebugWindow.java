package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiDebug;
import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiHoveredFlags;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

/**
 * Debug window (F8 in the editor): the textures cached on resource reload with their slice borders, and
 * Mod-Assembler's atlases of rendered items and text.
 */
@ApiStatus.Internal
final class TextureDebugWindow {
    private static final float[] ZOOM = {4.0F};

    private static boolean hovered;

    private TextureDebugWindow() {}

    // Whether the mouse was over the window last frame, so the editor leaves its clicks alone.
    static boolean hovered() {
        return hovered;
    }

    static void render() {
        float unit = ImGuiScaling.guiPixel();
        ImGui.setNextWindowPos(40.0F * unit, 40.0F * unit, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSize(360.0F * unit, 240.0F * unit, ImGuiCond.FirstUseEver);
        boolean visible = ImGui.begin("Texture debug");
        hovered = ImGui.isWindowHovered(ImGuiHoveredFlags.RootAndChildWindows);
        if (visible) {
            if (ImGui.beginTabBar("##texture_debug_tabs")) {
                if (ImGui.beginTabItem("Editor textures")) {
                    editorTextures();
                    ImGui.endTabItem();
                }
                if (ImGui.beginTabItem("Mod-Assembler atlases")) {
                    ImGuiDebug.atlases();
                    ImGui.endTabItem();
                }
                ImGui.endTabBar();
            }
        }
        ImGui.end();
    }

    private static void editorTextures() {
        ImGui.sliderFloat("Scale", ZOOM, 1.0F, 12.0F, "%.0fx");
        if (ImGui.beginChild("##textures", 0.0F, 0.0F, false, ImGuiWindowFlags.HorizontalScrollbar)) {
            float zoom = Math.round(ZOOM[0]);
            float right = ImGui.getCursorScreenPosX() + ImGui.getContentRegionAvailX();
            float spacing = ImGui.getStyle().getItemSpacingX();
            boolean first = true;
            float lastRight = 0.0F;
            for (ResourceLocation id : EditorCache.cachedTextures()) {
                BlockPainter.SliceMeta meta = BlockPainter.sliceMeta(id);
                float width = meta.width() * zoom;
                float height = meta.height() * zoom;
                if (!first && lastRight + spacing + width <= right) {
                    ImGui.sameLine();
                }
                first = false;
                float x = ImGui.getCursorScreenPosX();
                float y = ImGui.getCursorScreenPosY();
                ImGui.dummy(width, height);
                lastRight = x + width;
                if (!ImGui.isItemVisible()) {
                    continue;
                }
                ImDrawList drawList = ImGui.getWindowDrawList();
                drawList.addRectFilled(x, y, x + width, y + height, NpcImGui.colorU32(0xFF404040));
                ImGuiTextures.of(id).draw(drawList, x, y, width, height);
                borders(drawList, meta, x, y, zoom);
                if (ImGui.isItemHovered()) {
                    ImGui.setTooltip(id + "\n" + meta.width() + "x" + meta.height()
                            + "\nborder l " + meta.left() + " t " + meta.top() + " r " + meta.right() + " b " + meta.bottom()
                            + "\npadding l " + meta.padLeft() + " t " + meta.padTop() + " r " + meta.padRight() + " b " + meta.padBottom());
                }
            }
        }
        ImGui.endChild();
    }

    private static void borders(ImDrawList drawList, BlockPainter.SliceMeta meta, float x, float y, float zoom) {
        int color = NpcImGui.colorU32(0xB000FFFF);
        float right = x + meta.width() * zoom;
        float bottom = y + meta.height() * zoom;
        if (meta.left() > 0) {
            drawList.addLine(x + meta.left() * zoom, y, x + meta.left() * zoom, bottom, color);
        }
        if (meta.right() > 0) {
            drawList.addLine(right - meta.right() * zoom, y, right - meta.right() * zoom, bottom, color);
        }
        if (meta.top() > 0) {
            drawList.addLine(x, y + meta.top() * zoom, right, y + meta.top() * zoom, color);
        }
        if (meta.bottom() > 0) {
            drawList.addLine(x, bottom - meta.bottom() * zoom, right, bottom - meta.bottom() * zoom, color);
        }
    }
}
