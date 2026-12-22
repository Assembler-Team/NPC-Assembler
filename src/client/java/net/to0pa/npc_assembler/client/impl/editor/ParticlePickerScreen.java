package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiParticles;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiTexture;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.ImGuiListClipper;
import com.macuguita.imgui.callback.ImListClipperCallback;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

// Picks a particle from animated previews with search.
@ApiStatus.Internal
public final class ParticlePickerScreen extends ImGuiScreen {
    private static final float CELL = 22.0F;
    private static final int COLS = 12;
    private static final float BUTTON_H = 18.0F;

    private final EditorScreen parent;
    private final Consumer<ResourceLocation> onPick;
    private final List<ResourceLocation> all = new ArrayList<>();
    private List<ResourceLocation> shown = List.of();
    private final ImString search = new ImString(50);
    private final SmoothScroll scroll = SmoothScroll.create();
    private @Nullable Runnable pendingClose;

    public ParticlePickerScreen(EditorScreen parent, Consumer<ResourceLocation> onPick) {
        super(Component.translatable("npc_assembler.particle_picker.title"));
        this.parent = parent;
        this.onPick = onPick;
    }

    static void drawParticle(ImDrawList drawList, String id, float x, float y, float size) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
        Optional<ImGuiTexture> texture = key != null ? ImGuiParticles.texture(key) : Optional.empty();
        if (texture.isPresent()) {
            texture.get().draw(drawList, x, y, size, size);
            return;
        }
        ImGuiText unknown = ImGuiText.of(Component.literal("?")).withColor(Theme.get().panelText & 0xFFFFFF);
        unknown.draw(drawList, x + (size - unknown.width()) / 2.0F, y + (size - unknown.height()) / 2.0F);
    }

    @Override
    protected void init() {
        if (all.isEmpty()) {
            for (ResourceLocation key : BuiltInRegistries.PARTICLE_TYPE.keySet()) {
                if (BuiltInRegistries.PARTICLE_TYPE.get(key) instanceof SimpleParticleType) {
                    all.add(key);
                }
            }
            all.sort(Comparator.comparing(Object::toString));
        }
        refresh();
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

    private void refresh() {
        String query = search.get().toLowerCase(Locale.ROOT).trim();
        List<ResourceLocation> result = new ArrayList<>();
        for (ResourceLocation id : all) {
            if (query.isEmpty() || id.toString().contains(query)) {
                result.add(id);
            }
        }
        shown = result;
    }

    private static String label(ResourceLocation id) {
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);

        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        float cellPx = CELL * unit;
        float gridW = COLS * cellPx + 8.0F * unit;
        int visibleRows = Mth.clamp((int) ((displayH / unit - 96.0F) / CELL), 3, 8);
        float gridH = visibleRows * cellPx;

        NpcImGui.pushPickerStyle(unit);
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        if (ImGuiPanel.LIGHT.begin("##particle_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            int panelText = Theme.get().panelText & 0xFFFFFF;
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD)).withColor(panelText).submit();
            ImGuiText count = ImGuiText.of(Component.literal(Integer.toString(shown.size()))).withColor(panelText);
            ImGui.sameLine(Math.max(0.0F, gridW - count.width()));
            count.submit();

            ImGui.setNextItemWidth(gridW);
            if (TextFields.field("particle_search", Component.translatable("npc_assembler.picker.search").getString(), search)) {
                refresh();
                scroll.reset();
            }

            NpcImGui.gap(unit, 2.0F);

            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
            if (ImGui.beginChild("##particle_grid", gridW, gridH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
                scroll.apply();
                if (shown.isEmpty()) {
                    ImGuiText.of(Component.translatable("npc_assembler.particle_picker.nothing"))
                            .withColor(panelText)
                            .submit();
                } else {
                    int totalRows = (shown.size() + COLS - 1) / COLS;
                    ImDrawList drawList = ImGui.getWindowDrawList();
                    ImGuiListClipper.forEach(totalRows, Math.round(cellPx), new ImListClipperCallback() {
                        @Override
                        public void accept(int row) {
                            float rowY = ImGui.getCursorScreenPosY();
                            float rowX = ImGui.getCursorScreenPosX();
                            ImGui.dummy(COLS * cellPx, cellPx);
                            for (int col = 0; col < COLS; col++) {
                                int index = row * COLS + col;
                                if (index >= shown.size()) {
                                    break;
                                }
                                float cx = rowX + col * cellPx;
                                float cy = rowY + 0;
                                ImGui.setCursorScreenPos(cx, cy);
                                ImGui.pushID(index);
                                boolean clicked = ImGui.invisibleButton("##p", cellPx, cellPx);
                                boolean hovered = ImGui.isItemHovered();
                                drawList.addRectFilled(cx + unit, cy + unit, cx + cellPx - unit, cy + cellPx - unit,
                                        NpcImGui.colorU32(0xFF373737));
                                ResourceLocation id = shown.get(index);
                                drawParticle(drawList, id.toString(), cx + 3.0F * unit, cy + 3.0F * unit, cellPx - 6.0F * unit);
                                if (hovered) {
                                    drawList.addRectFilled(cx + unit, cy + unit, cx + cellPx - unit, cy + cellPx - unit,
                                            NpcImGui.colorU32(0x60FFFFFF));
                                    ImGuiWidgets.tooltip(Component.literal(label(id)));
                                }
                                if (clicked) {
                                    pendingClose = () -> {
                                        onClose();
                                        onPick.accept(id);
                                        parent.rebuildInspector();
                                    };
                                }
                                ImGui.popID();
                            }
                            ImGui.setCursorScreenPos(rowX, rowY + cellPx);
                        }
                    });
                }
            }
            ImGui.endChild();
            ImGui.popStyleColor();

            NpcImGui.gap(unit, 2.0F);
            float cancelW = 56.0F * unit;
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, gridW - cancelW));
            if (ImGuiButton.of(Component.translatable("gui.cancel")).withSize(cancelW, BUTTON_H * unit).submit()) {
                pendingClose = this::onClose;
            }
        }
        ImGuiPanel.LIGHT.end();
        NpcImGui.popPickerStyle();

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
