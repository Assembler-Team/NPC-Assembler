package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.mod_assembler.client.api.ImGuiScaling;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import org.jetbrains.annotations.ApiStatus;

/**
 * Draws ImGui tooltips like Minecraft's own: the dark purple box with its gradient frame and white text.
 * Hooked into mod_assembler's tooltips (TooltipsMixin), so every tooltip of the editor screens gets it.
 */
@ApiStatus.Internal
public final class VanillaTooltip {
    // Minecraft's TooltipRenderUtil colors (ARGB)
    private static final int BACKGROUND = 0xF0100010;
    private static final int BORDER_TOP = 0x505000FF;
    private static final int BORDER_BOTTOM = 0x5028007F;
    private static final int TEXT = 0xFFFFFFFF;
    // the text sits this many GUI pixels inside the outer edge of the box
    private static final float TEXT_INSET = 4.0F;

    private static int depth;
    private static float paddingX;
    private static float paddingY;

    private VanillaTooltip() {}

    // Right before ImGui.beginTooltip(): no ImGui background or border, white text.
    public static void beforeBegin() {
        paddingX = ImGui.getStyle().getWindowPaddingX();
        paddingY = ImGui.getStyle().getWindowPaddingY();
        ImGui.pushStyleColor(ImGuiCol.PopupBg, 0);
        ImGui.pushStyleColor(ImGuiCol.Border, 0);
        ImGui.pushStyleColor(ImGuiCol.BorderShadow, 0);
        ImGui.pushStyleColor(ImGuiCol.Text, NpcImGui.colorU32(TEXT));
        depth++;
    }

    // The content is drawn on the upper channel, so the box can go under it once its size is known.
    public static void afterBegin() {
        ImDrawList drawList = ImGui.getWindowDrawList();
        drawList.channelsSplit(2);
        drawList.channelsSetCurrent(1);
    }

    // Right before ImGui.endTooltip(): the box under the content, then our colors are taken off again.
    public static void beforeEnd() {
        if (depth <= 0) {
            return;
        }
        depth--;
        ImDrawList drawList = ImGui.getWindowDrawList();
        drawList.channelsSetCurrent(0);
        float unit = ImGuiScaling.guiPixel();
        float insetX = Math.max(0.0F, paddingX - TEXT_INSET * unit);
        float insetY = Math.max(0.0F, paddingY - TEXT_INSET * unit);
        float x0 = ImGui.getWindowPosX() + insetX;
        float y0 = ImGui.getWindowPosY() + insetY;
        float x1 = ImGui.getWindowPosX() + ImGui.getWindowWidth() - insetX;
        float y1 = ImGui.getWindowPosY() + ImGui.getWindowHeight() - insetY;
        if (x1 - x0 > 2.0F * unit && y1 - y0 > 2.0F * unit) {
            drawBox(drawList, unit, x0, y0, x1, y1);
        }
        drawList.channelsMerge();
        ImGui.popStyleColor(4);
    }

    // Minecraft's tooltip box filling (x0, y0)-(x1, y1), its corners cut off.
    public static void drawBox(ImDrawList drawList, float unit, float x0, float y0, float x1, float y1) {
        int background = NpcImGui.colorU32(BACKGROUND);
        int top = NpcImGui.colorU32(BORDER_TOP);
        int bottom = NpcImGui.colorU32(BORDER_BOTTOM);
        float u = unit;
        // background: a rectangle one pixel in on every side, plus the four edges without their corners
        drawList.addRectFilled(x0 + u, y0 + u, x1 - u, y1 - u, background);
        drawList.addRectFilled(x0 + u, y0, x1 - u, y0 + u, background);
        drawList.addRectFilled(x0 + u, y1 - u, x1 - u, y1, background);
        drawList.addRectFilled(x0, y0 + u, x0 + u, y1 - u, background);
        drawList.addRectFilled(x1 - u, y0 + u, x1, y1 - u, background);
        // the frame: a one pixel outline, one pixel inside the edge, purple fading downwards
        float fx0 = x0 + u;
        float fy0 = y0 + u;
        float fx1 = x1 - u;
        float fy1 = y1 - u;
        drawList.addRectFilled(fx0, fy0, fx1, fy0 + u, top);
        drawList.addRectFilled(fx0, fy1 - u, fx1, fy1, bottom);
        drawList.addRectFilledMultiColor(fx0, fy0 + u, fx0 + u, fy1 - u, top, top, bottom, bottom);
        drawList.addRectFilledMultiColor(fx1 - u, fy0 + u, fx1, fy1 - u, top, top, bottom, bottom);
    }
}
