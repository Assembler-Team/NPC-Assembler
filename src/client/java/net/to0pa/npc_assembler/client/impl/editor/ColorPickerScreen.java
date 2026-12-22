package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiTexture;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiKey;
import com.macuguita.imgui.flag.ImGuiMouseButton;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

// A Photoshop-style HSV color picker over the editor (or over another modal such as the text editor).
@ApiStatus.Internal
public final class ColorPickerScreen extends ImGuiScreen {
    // To0pa's color_picker.png (158x175), drawn 1:1 on GUI pixels; the positions are those of its dark wells
    private static final ResourceLocation FRAME = NpcAssembler.id("textures/gui/editor/ui/color_picker.png");
    private static final ResourceLocation SELECTORS = NpcAssembler.id("textures/gui/editor/ui/color_selectors.png");
    private static final int FRAME_W = 158;
    private static final int FRAME_H = 175;
    private static final int SELECTORS_W = 10;
    private static final int SELECTORS_H = 19;
    private static final int SQUARE_X = 10;
    private static final int SQUARE_Y = 17;
    private static final int SQUARE_SIZE = 112;
    private static final int BAR_X = 132;
    private static final int BAR_Y = 17;
    private static final int BAR_W = 12;
    private static final int BAR_H = 112;
    private static final int ARROW_X = 145;
    private static final int ARROW_W = 8;
    // sprites in color_selectors.png
    private static final int RING_SIZE = 4;
    private static final int RING_BLACK_V = 1;
    private static final int RING_WHITE_V = 6;
    private static final int ARROW_U = 1;
    private static final int ARROW_V = 13;
    private static final int ARROW_H = 5;
    private static final int TITLE_COLOR = 0x404040;
    private static final int FIELD_H = 16;
    private static final int HISTORY_X = 6;
    private static final int HISTORY_Y = 136;
    private static final int HISTORY_SIZE = 12;
    private static final int HISTORY_PITCH = 15;
    private static final int BOTTOM_Y = 154;
    private static final int COMPARE_X = 6;
    private static final int COMPARE_W = 34;
    private static final int HASH_X = 44;
    private static final int HEX_X = 50;
    private static final int HEX_W = 66;
    private static final int OK_X = 122;
    private static final int OK_W = 29;

    private final Screen parent;
    private final IntConsumer onPick;
    private final int oldColor;
    private final ImString hexField = new ImString(7);
    private float hue;
    private float saturation;
    private float brightness;
    private boolean draggingSquare;
    private boolean draggingHue;
    private @Nullable Runnable pendingClose;

    public ColorPickerScreen(Screen parent, int startColor, IntConsumer onPick) {
        super(Component.translatable("npc_assembler.editor.color_picker"));
        this.parent = parent;
        this.onPick = onPick;
        this.oldColor = startColor & 0xFFFFFF;
        setFromRgb(startColor);
        syncHex();
    }

    @Override
    public ImGuiTheme theme() {
        return NpcImGui.THEME;
    }

    @Override
    public boolean drawsBackground() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);

        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        float frameW = FRAME_W * unit;
        float frameH = FRAME_H * unit;
        // on whole GUI pixels, so the pixel art stays sharp
        float left = (float) Math.floor((displayW - frameW) / 2.0F / unit) * unit;
        float top = (float) Math.floor((displayH - frameH) / 2.0F / unit) * unit;
        ImGui.setNextWindowPos(left, top);
        ImGui.setNextWindowSize(frameW, frameH);

        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 0.0F);
        int flags = ImGuiWindowFlags.NoDecoration | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoBackground
                | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse;
        if (ImGui.begin("##color_picker", flags)) {
            ImDrawList drawList = ImGui.getWindowDrawList();
            // To0pa's frame (the pre-ImGui look), 1:1 on GUI pixels, with the theme's drop shadow
            NpcImGui.drawShadowed(drawList, ImGuiSprite.ofTexture(FRAME), left, top, frameW, frameH);
            ImGuiText.of(title).withColor(TITLE_COLOR).draw(drawList, left + 5.0F * unit, top + 5.0F * unit);

            renderSvSquareAndHue(drawList, left, top, unit);
            renderHistory(drawList, left, top, unit);
            renderBottomBar(drawList, left, top, unit);

            if (ImGui.isMouseClicked(ImGuiMouseButton.Left) && !ImGui.isMouseHoveringRect(left, top, left + frameW, top + frameH)) {
                pendingClose = this::onClose; // click outside cancels
            }
        }
        ImGui.end();
        ImGui.popStyleVar(3);

        if (pendingClose != null) {
            Runnable action = pendingClose;
            pendingClose = null;
            action.run();
        }
    }

    private void spot(float left, float top, float unit, float x, float y) {
        ImGui.setCursorScreenPos(left + x * unit, top + y * unit);
    }

    // a part of color_selectors.png, in its pixels
    private static void drawSelector(ImDrawList drawList, float x, float y, float unit, int u, int v, int w, int h) {
        ImGuiTexture tex = ImGuiTextures.of(SELECTORS);
        float du = tex.u1() - tex.u0();
        float dv = tex.v1() - tex.v0();
        drawList.addImage(tex.textureId(), x, y, x + w * unit, y + h * unit,
                tex.u0() + du * u / SELECTORS_W, tex.v0() + dv * v / SELECTORS_H,
                tex.u0() + du * (u + w) / SELECTORS_W, tex.v0() + dv * (v + h) / SELECTORS_H);
    }

    private void renderSvSquareAndHue(ImDrawList drawList, float left, float top, float unit) {
        float x0 = left + SQUARE_X * unit;
        float y0 = top + SQUARE_Y * unit;
        float squarePx = SQUARE_SIZE * unit;

        spot(left, top, unit, SQUARE_X, SQUARE_Y);
        ImGui.invisibleButton("##sv_square", squarePx, squarePx);
        if (ImGui.isItemActive() || (ImGui.isItemHovered() && ImGui.isMouseClicked(ImGuiMouseButton.Left))) {
            draggingSquare = true;
        }
        if (draggingSquare) {
            if (ImGui.isMouseDown(ImGuiMouseButton.Left)) {
                saturation = Mth.clamp((ImGui.getMousePosX() - x0) / unit / (SQUARE_SIZE - 1), 0.0F, 1.0F);
                brightness = 1.0F - Mth.clamp((ImGui.getMousePosY() - y0) / unit / (SQUARE_SIZE - 1), 0.0F, 1.0F);
                syncHex();
            } else {
                draggingSquare = false;
            }
        }
        int pureHue = Mth.hsvToRgb(hue, 1.0F, 1.0F) & 0xFFFFFF;
        drawList.addRectFilledMultiColor(x0, y0, x0 + squarePx, y0 + squarePx,
                NpcImGui.colorU32(0xFFFFFFFF), NpcImGui.colorU32(0xFF000000 | pureHue),
                NpcImGui.colorU32(0xFF000000 | pureHue), NpcImGui.colorU32(0xFFFFFFFF));
        drawList.addRectFilledMultiColor(x0, y0, x0 + squarePx, y0 + squarePx,
                NpcImGui.colorU32(0x00000000), NpcImGui.colorU32(0x00000000),
                NpcImGui.colorU32(0xFF000000), NpcImGui.colorU32(0xFF000000));

        // round selector: black on light colors, white on dark ones, kept inside the well
        float pointX = x0 + Math.round(saturation * (SQUARE_SIZE - 1)) * unit;
        float pointY = y0 + Math.round((1.0F - brightness) * (SQUARE_SIZE - 1)) * unit;
        drawList.pushClipRect(x0, y0, x0 + squarePx, y0 + squarePx, true);
        drawSelector(drawList, pointX - RING_SIZE / 2 * unit, pointY - RING_SIZE / 2 * unit, unit, 1,
                isLight(rgb()) ? RING_BLACK_V : RING_WHITE_V, RING_SIZE, RING_SIZE);
        drawList.popClipRect();

        // hue bar: red at the top, then magenta, blue, cyan, green, yellow, and red at the bottom
        float hx0 = left + BAR_X * unit;
        float hy0 = top + BAR_Y * unit;
        spot(left, top, unit, BAR_X, BAR_Y - 2);
        ImGui.invisibleButton("##hue_bar", (ARROW_X + ARROW_W - BAR_X + 1) * unit, (BAR_H + 4) * unit);
        if (ImGui.isItemActive() || (ImGui.isItemHovered() && ImGui.isMouseClicked(ImGuiMouseButton.Left))) {
            draggingHue = true;
        }
        if (draggingHue) {
            if (ImGui.isMouseDown(ImGuiMouseButton.Left)) {
                int row = Mth.clamp(Math.round((ImGui.getMousePosY() - hy0) / unit), 0, BAR_H - 1);
                hue = hueAt(row);
                syncHex();
            } else {
                draggingHue = false;
            }
        }
        for (int row = 0; row < BAR_H; row++) {
            drawList.addRectFilled(hx0, hy0 + row * unit, hx0 + BAR_W * unit, hy0 + (row + 1) * unit,
                    NpcImGui.colorU32(0xFF000000 | Mth.hsvToRgb(hueAt(row), 1.0F, 1.0F)));
        }
        float arrowY = hy0 + (hueRow() - ARROW_H / 2) * unit;
        drawSelector(drawList, left + ARROW_X * unit, arrowY, unit, ARROW_U, ARROW_V, ARROW_W, ARROW_H);
    }

    // Hue at a row of the bar
    private static float hueAt(int row) {
        return Mth.positiveModulo(1.0F - row / (float) (BAR_H - 1), 1.0F);
    }

    private int hueRow() {
        return Math.round((hue == 0.0F ? 0.0F : 1.0F - hue) * (BAR_H - 1));
    }

    private void renderHistory(ImDrawList drawList, float left, float top, float unit) {
        List<Integer> colors = ColorHistory.colors();
        float size = HISTORY_SIZE * unit;
        for (int i = 0; i < ColorHistory.SIZE; i++) {
            float x = left + (HISTORY_X + i * HISTORY_PITCH) * unit;
            float y = top + HISTORY_Y * unit;
            boolean hasColor = i < colors.size();
            spot(left, top, unit, HISTORY_X + i * HISTORY_PITCH, HISTORY_Y);
            boolean clicked = ImGui.invisibleButton("##hist_" + i, size, size);
            boolean hovered = ImGui.isItemHovered();
            int fill = hasColor ? 0xFF000000 | colors.get(i) : 0xFF464646;
            drawList.addRectFilled(x, y, x + size, y + size, NpcImGui.colorU32(0xFF000000));
            drawList.addRectFilled(x + unit, y + unit, x + size - unit, y + size - unit, NpcImGui.colorU32(fill));
            if (hasColor && hovered) {
                drawList.addRect(x, y, x + size, y + size, NpcImGui.colorU32(0xFFFFFFFF), 0.0F, 0, unit);
            }
            if (hasColor && clicked) {
                setFromRgb(colors.get(i));
                syncHex();
            }
        }
    }

    private void renderBottomBar(ImDrawList drawList, float left, float top, float unit) {
        float h = FIELD_H * unit;
        float x = left + COMPARE_X * unit;
        float y = top + BOTTOM_Y * unit;
        float compareW = COMPARE_W * unit;
        float middle = x + compareW / 2.0F;
        drawList.addRectFilled(x, y, x + compareW, y + h, NpcImGui.colorU32(0xFF000000));
        drawList.addRectFilled(x + unit, y + unit, middle, y + h - unit, NpcImGui.colorU32(0xFF000000 | oldColor));
        drawList.addRectFilled(middle, y + unit, x + compareW - unit, y + h - unit, NpcImGui.colorU32(0xFF000000 | rgb()));
        ImGuiText.of(Component.literal("#")).withColor(TITLE_COLOR)
                .draw(drawList, left + HASH_X * unit, top + (BOTTOM_Y + 4) * unit);

        spot(left, top, unit, HEX_X, BOTTOM_Y);
        ImGui.setNextItemWidth(HEX_W * unit);
        if (TextFields.field("hex", hexField)) {
            String raw = hexField.get().replaceAll("[^0-9A-Fa-f]", "");
            if (raw.length() > 6) {
                raw = raw.substring(0, 6);
            }
            if (!raw.equals(hexField.get())) {
                hexField.set(raw);
            }
            if (raw.length() == 6) {
                setFromRgb(Integer.parseInt(raw, 16));
            }
        }
        boolean enter = TextFields.lastEnter();
        spot(left, top, unit, OK_X, BOTTOM_Y);
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.color_ok"))
                .withSize(OK_W * unit, h)
                .withId("color_ok")
                .submit() || enter) {
            pendingClose = this::confirm;
        }
    }

    private void confirm() {
        int picked = rgb();
        ColorHistory.add(picked);
        onPick.accept(picked);
        onClose();
    }

    private int rgb() {
        return Mth.hsvToRgb(hue, saturation, brightness) & 0xFFFFFF;
    }

    private void syncHex() {
        hexField.set(String.format(Locale.ROOT, "%06X", rgb()));
    }

    private void setFromRgb(int color) {
        float red = (color >> 16 & 0xFF) / 255.0F;
        float green = (color >> 8 & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float delta = max - min;
        brightness = max;
        saturation = max == 0.0F ? 0.0F : delta / max;
        if (delta == 0.0F) {
            return;
        }
        float sixths;
        if (max == red) {
            sixths = (green - blue) / delta;
        } else if (max == green) {
            sixths = 2.0F + (blue - red) / delta;
        } else {
            sixths = 4.0F + (red - green) / delta;
        }
        hue = Mth.positiveModulo(sixths / 6.0F, 1.0F);
    }

    private static boolean isLight(int color) {
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        return red * 0.299F + green * 0.587F + blue * 0.114F > 127.5F;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
        if (parent instanceof EditorScreen editor) {
            editor.rebuildInspector();
        }
    }
}
