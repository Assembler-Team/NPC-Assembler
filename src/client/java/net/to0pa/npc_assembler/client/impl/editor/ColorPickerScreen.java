package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.mod_assembler.client.api.ImGuiScaling;
import com.macuguita.mod_assembler.client.api.ImGuiScreen;
import com.macuguita.mod_assembler.client.api.render.ImGuiText;
import com.macuguita.mod_assembler.client.api.theme.ImGuiTheme;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButton;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButtonStyle;
import com.macuguita.mod_assembler.client.api.widget.ImGuiPanel;
import com.macuguita.mod_assembler.client.api.widget.ImGuiWidgets;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiKey;
import imgui.flag.ImGuiMouseButton;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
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
    private static final float SQUARE_SIZE = 112.0F;
    private static final float HUE_W = 14.0F;
    private static final float HUE_GAP = 8.0F;
    private static final float HISTORY_SIZE = 12.0F;
    private static final float HISTORY_GAP = 3.0F;
    private static final float BOTTOM_H = 16.0F;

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
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);

        if (ImGuiPanel.LIGHT.begin("##color_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD))
                    .withColor(Theme.get().panelText & 0xFFFFFF)
                    .submit();
            ImGui.dummy(1.0F, 2.0F * unit);

            renderSvSquareAndHue(unit);
            ImGui.dummy(1.0F, 4.0F * unit);
            renderHistory(unit);
            ImGui.dummy(1.0F, 4.0F * unit);
            renderBottomBar(unit);
        }
        ImGuiPanel.LIGHT.end();

        if (pendingClose != null) {
            Runnable action = pendingClose;
            pendingClose = null;
            action.run();
        }
    }

    private void renderSvSquareAndHue(float unit) {
        float squarePx = SQUARE_SIZE * unit;
        float huePx = HUE_W * unit;
        float gapPx = HUE_GAP * unit;
        float x0 = ImGui.getCursorScreenPosX();
        float y0 = ImGui.getCursorScreenPosY();
        ImDrawList drawList = ImGui.getWindowDrawList();

        // Saturation-Value square
        ImGui.invisibleButton("##sv_square", squarePx, squarePx);
        if (ImGui.isItemActive() || (ImGui.isItemHovered() && ImGui.isMouseClicked(ImGuiMouseButton.Left))) {
            draggingSquare = true;
        }
        if (draggingSquare) {
            if (ImGui.isMouseDown(ImGuiMouseButton.Left)) {
                saturation = Mth.clamp((ImGui.getMousePosX() - x0) / squarePx, 0.0F, 1.0F);
                brightness = 1.0F - Mth.clamp((ImGui.getMousePosY() - y0) / squarePx, 0.0F, 1.0F);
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
        drawList.addRect(x0, y0, x0 + squarePx, y0 + squarePx, NpcImGui.colorU32(0xFF000000), 0.0F, 0, unit);

        float dotX = x0 + saturation * squarePx;
        float dotY = y0 + (1.0F - brightness) * squarePx;
        int ringCol = isLight(rgb()) ? NpcImGui.colorU32(0xFF000000) : NpcImGui.colorU32(0xFFFFFFFF);
        drawList.addCircle(dotX, dotY, 3.0F * unit, ringCol, 12, 1.5F * unit);

        // Hue bar
        ImGui.sameLine(0.0F, gapPx);
        float hx0 = ImGui.getCursorScreenPosX();
        float hy0 = ImGui.getCursorScreenPosY();
        ImGui.invisibleButton("##hue_bar", huePx, squarePx);
        if (ImGui.isItemActive() || (ImGui.isItemHovered() && ImGui.isMouseClicked(ImGuiMouseButton.Left))) {
            draggingHue = true;
        }
        if (draggingHue) {
            if (ImGui.isMouseDown(ImGuiMouseButton.Left)) {
                float frac = Mth.clamp((ImGui.getMousePosY() - hy0) / squarePx, 0.0F, 1.0F);
                hue = Mth.positiveModulo(1.0F - frac, 1.0F);
                syncHex();
            } else {
                draggingHue = false;
            }
        }
        int[] stops = {0xFFFF0000, 0xFFFF00FF, 0xFF0000FF, 0xFF00FFFF, 0xFF00FF00, 0xFFFFFF00, 0xFFFF0000};
        float segH = squarePx / 6.0F;
        for (int i = 0; i < 6; i++) {
            int upperColor = NpcImGui.colorU32(stops[i]);
            int lowerColor = NpcImGui.colorU32(stops[i + 1]);
            drawList.addRectFilledMultiColor(hx0, hy0 + i * segH, hx0 + huePx, hy0 + (i + 1) * segH,
                    upperColor, upperColor, lowerColor, lowerColor);
        }
        drawList.addRect(hx0, hy0, hx0 + huePx, hy0 + squarePx, NpcImGui.colorU32(0xFF000000), 0.0F, 0, unit);
        float markerY = hy0 + (hue == 0.0F ? 0.0F : 1.0F - hue) * squarePx;
        drawList.addRect(hx0 - unit, markerY - 1.5F * unit, hx0 + huePx + unit, markerY + 1.5F * unit,
                NpcImGui.colorU32(0xFFFFFFFF), 0.0F, 0, 1.5F * unit);
    }

    private void renderHistory(float unit) {
        List<Integer> colors = ColorHistory.colors();
        float size = HISTORY_SIZE * unit;
        float gap = HISTORY_GAP * unit;
        ImDrawList drawList = ImGui.getWindowDrawList();
        for (int i = 0; i < ColorHistory.SIZE; i++) {
            if (i > 0) {
                ImGui.sameLine(0.0F, gap);
            }
            float x = ImGui.getCursorScreenPosX();
            float y = ImGui.getCursorScreenPosY();
            boolean hasColor = i < colors.size();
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

    private void renderBottomBar(float unit) {
        float h = BOTTOM_H * unit;
        float compareW = 32.0F * unit;
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        ImGui.dummy(compareW, h);
        ImDrawList drawList = ImGui.getWindowDrawList();
        drawList.addRectFilled(x, y, x + compareW, y + h, NpcImGui.colorU32(0xFF000000));
        drawList.addRectFilled(x + unit, y + unit, x + compareW / 2.0F, y + h - unit, NpcImGui.colorU32(0xFF000000 | oldColor));
        drawList.addRectFilled(x + compareW / 2.0F, y + unit, x + compareW - unit, y + h - unit, NpcImGui.colorU32(0xFF000000 | rgb()));

        ImGui.sameLine(0.0F, 4.0F * unit);
        ImGuiWidgets.label(Component.literal("#"));
        ImGui.sameLine(0.0F, 2.0F * unit);
        ImGui.setNextItemWidth(56.0F * unit);
        if (ImGuiWidgets.textField("hex", hexField)) {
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
        boolean enter = ImGui.isItemFocused()
                && (ImGui.isKeyPressed(ImGuiKey.Enter, false) || ImGui.isKeyPressed(ImGuiKey.KeypadEnter, false));
        ImGui.sameLine(0.0F, 4.0F * unit);
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.color_ok"))
                .withStyle(ImGuiButtonStyle.PRIMARY)
                .withSize(32.0F * unit, h)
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
