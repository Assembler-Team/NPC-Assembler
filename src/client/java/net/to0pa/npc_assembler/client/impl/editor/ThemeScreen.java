package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.theme.Theme;
import net.to0pa.npc_assembler.impl.theme.Themes;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// Theme picker modal over the editor: responsive card grid showing each data-pack theme's colors and name.
@ApiStatus.Internal
public final class ThemeScreen extends ImGuiScreen {
    private static final float CARD_W = 76.0F;
    private static final float CARD_H = 64.0F;
    private static final float GAP = 6.0F;
    private static final float BUTTON_H = 18.0F;

    private final EditorScreen parent;
    private final Consumer<String> onPick;
    private final String current;
    private final SmoothScroll scroll = SmoothScroll.create();
    private List<Themes.ThemeEntry> themes = List.of();
    private @Nullable Runnable pendingClose;

    public ThemeScreen(EditorScreen parent, NpcInfo info, Consumer<String> onPick) {
        super(Component.translatable("npc_assembler.theme_picker.title"));
        this.parent = parent;
        this.onPick = onPick;
        this.current = info.theme;
    }

    @Override
    protected void init() {
        themes = new ArrayList<>(Themes.all());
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
        int cols = Mth.clamp((int) ((displayW / unit - 56.0F + GAP) / (CARD_W + GAP)), 1, 5);
        int rows = Math.max(1, (themes.size() + cols - 1) / cols);
        float gridW = (cols * CARD_W + (cols - 1) * GAP + 10.0F) * unit;
        float contentH = (rows * CARD_H + (rows - 1) * GAP) * unit;
        float viewH = Mth.clamp(displayH - 80.0F * unit, CARD_H * 0.6F * unit, Math.max(CARD_H * unit, contentH));

        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        if (ImGuiPanel.LIGHT.begin("##theme_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD))
                    .withColor(Theme.get().panelText & 0xFFFFFF)
                    .submit();
            ImGui.dummy(1.0F, 3.0F * unit);

            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
            if (ImGui.beginChild("##themes_grid", gridW, viewH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
                scroll.apply();
                ImDrawList drawList = ImGui.getWindowDrawList();
                ImGuiSprite normal = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_BLUE);
                ImGuiSprite hover = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_HOVER);
                ImGuiSprite selectedSprite = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_SELECTED);
                float cw = CARD_W * unit;
                float ch = CARD_H * unit;
                float gapPx = GAP * unit;

                for (int i = 0; i < themes.size(); i++) {
                    if (i % cols != 0) {
                        ImGui.sameLine(0.0F, gapPx);
                    }
                    Themes.ThemeEntry entry = themes.get(i);
                    Theme card = entry.theme();
                    boolean isSelected = entry.id().toString().equals(current);
                    float x = ImGui.getCursorScreenPosX();
                    float y = ImGui.getCursorScreenPosY();
                    ImGui.pushID(i);
                    boolean clicked = ImGui.invisibleButton("##card", cw, ch);
                    boolean hovered = ImGui.isItemHovered();
                    if (ImGui.isItemVisible()) {
                        (isSelected ? selectedSprite : hovered ? hover : normal).draw(drawList, x, y, cw, ch);
                        float sx = x + 6.0F * unit;
                        float sy = y + 6.0F * unit;
                        float sw = cw - 12.0F * unit;
                        float sh = 22.0F * unit;
                        drawList.addRectFilled(sx, sy, sx + sw, sy + sh, NpcImGui.colorU32(0xFF000000 | card.editorPanel));
                        ImGuiText sample = ImGuiText.of(Component.literal("Aa")).withColor(card.dialogText & 0xFFFFFF);
                        sample.draw(drawList, sx + (sw - sample.width()) / 2.0F, sy + (sh - sample.height()) / 2.0F);
                        ImGuiText name = ImGuiText.of(Themes.name(entry))
                                .withShadow()
                                .wrapped(cw - 8.0F * unit)
                                .centered();
                        name.draw(drawList, x + (cw - name.width()) / 2.0F, sy + sh + 4.0F * unit);
                    }
                    if (clicked) {
                        String id = entry.id().toString();
                        pendingClose = () -> {
                            onClose();
                            onPick.accept(id);
                            parent.rebuildInspector();
                        };
                    }
                    ImGui.popID();
                }
            }
            ImGui.endChild();
            ImGui.popStyleColor();

            ImGui.dummy(1.0F, 3.0F * unit);
            float cancelW = 56.0F * unit;
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, gridW - cancelW));
            if (ImGuiButton.of(Component.translatable("gui.cancel")).withSize(cancelW, BUTTON_H * unit).submit()) {
                pendingClose = this::onClose;
            }
        }
        ImGuiPanel.LIGHT.end();

        if (pendingClose != null) {
            Runnable action = pendingClose;
            pendingClose = null;
            action.run();
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
