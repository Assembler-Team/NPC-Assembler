package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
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
import com.macuguita.imgui.flag.ImGuiStyleVar;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

@ApiStatus.Internal
public final class SoundPickerScreen extends ImGuiScreen {
    private static final float LIST_W = 266.0F;
    private static final float ROW_H = 14.0F;
    private static final float PLAY_W = 14.0F;
    private static final float BUTTON_H = 18.0F;

    private final EditorScreen parent;
    private final Consumer<ResourceLocation> onPick;
    private final List<ResourceLocation> all = new ArrayList<>();
    private List<ResourceLocation> shown = List.of();
    private final ImString search = new ImString(80);
    private final SmoothScroll scroll = SmoothScroll.create();
    private @Nullable Runnable pendingClose;

    public SoundPickerScreen(EditorScreen parent, Consumer<ResourceLocation> onPick) {
        super(Component.translatable("npc_assembler.sound_picker.title"));
        this.parent = parent;
        this.onPick = onPick;
    }

    static void preview(String sound, float volume, float pitch) {
        ResourceLocation key = sound == null ? null : ResourceLocation.tryParse(sound.trim().toLowerCase(Locale.ROOT));
        if (key == null) {
            return;
        }
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(key), pitch, Math.min(1.0F, volume)));
    }

    @Override
    protected void init() {
        if (all.isEmpty() && minecraft != null) {
            all.addAll(minecraft.getSoundManager().getAvailableSounds());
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
        String[] words = search.get().toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<ResourceLocation> result = new ArrayList<>();
        for (ResourceLocation id : all) {
            String text = id.toString();
            boolean match = true;
            for (String word : words) {
                if (!word.isEmpty() && !text.contains(word)) {
                    match = false;
                    break;
                }
            }
            if (match) {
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
        float listW = LIST_W * unit;
        float rowH = ROW_H * unit;
        int visibleRows = Mth.clamp((int) ((displayH / unit - 90.0F) / ROW_H), 4, 16);
        float listH = visibleRows * rowH;

        NpcImGui.pushPickerStyle(unit);
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        if (ImGuiPanel.LIGHT.begin("##sound_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            int panelText = Theme.get().panelText & 0xFFFFFF;
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD)).withColor(panelText).submit();
            ImGuiText count = ImGuiText.of(Component.literal(Integer.toString(shown.size()))).withColor(panelText);
            ImGui.sameLine(Math.max(0.0F, listW - count.width()));
            count.submit();

            ImGui.setNextItemWidth(listW);
            if (TextFields.field("sound_search", Component.translatable("npc_assembler.picker.search").getString(), search)) {
                refresh();
                scroll.reset();
            }

            NpcImGui.gap(unit, 2.0F);

            ImGui.pushStyleColor(ImGuiCol.ChildBg, NpcImGui.colorU32(0x30000000));
            if (ImGui.beginChild("##sound_list", listW, listH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
                scroll.apply();
                // rows touch each other, like the old list (and the clipper's row height stays true)
                ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 0.0F);
                if (shown.isEmpty()) {
                    ImGuiText.of(Component.translatable("npc_assembler.sound_picker.nothing"))
                            .withColor(panelText)
                            .submit();
                } else {
                    float availW = ImGui.getContentRegionAvailX();
                    float playW = PLAY_W * unit;
                    ImDrawList drawList = ImGui.getWindowDrawList();
                    ImGuiListClipper.forEach(shown.size(), Math.round(rowH), new ImListClipperCallback() {
                        @Override
                        public void accept(int index) {
                            ResourceLocation id = shown.get(index);
                            float rx = ImGui.getCursorScreenPosX();
                            float ry = ImGui.getCursorScreenPosY();
                            ImGui.pushID(index);
                            boolean clicked = ImGui.invisibleButton("##snd", availW, rowH);
                            boolean hovered = ImGui.isItemHovered();
                            boolean onPlay = hovered && ImGui.getMousePosX() < rx + playW;
                            if (hovered) {
                                float hx1 = onPlay ? rx : rx + playW;
                                float hx2 = onPlay ? rx + playW : rx + availW;
                                drawList.addRectFilled(hx1, ry, hx2, ry + rowH, NpcImGui.colorU32(0x50FFFFFF));
                            }
                            // Play icon, in whole pixels like before: four columns, 8, 6, 4 and 2 pixels tall
                            float px = rx + 4.0F * unit;
                            float py = ry + 3.0F * unit;
                            int playColor = NpcImGui.colorU32(0xFF000000 | panelText);
                            for (int i = 0; i < 4; i++) {
                                drawList.addRectFilled(px + i * unit, py + i * unit, px + (i + 1) * unit,
                                        py + (8 - i) * unit, playColor);
                            }
                            ImGuiText.of(Component.literal(label(id)))
                                    .withColor(panelText)
                                    .scrolling(Math.max(10.0F * unit, availW - playW - 4.0F * unit))
                                    .draw(drawList, rx + playW + 2.0F * unit, ry + 3.0F * unit);
                            if (onPlay) {
                                ImGuiWidgets.tooltip(Component.translatable("npc_assembler.sound_picker.play"));
                            }
                            if (clicked) {
                                if (onPlay) {
                                    preview(id.toString(), 1.0F, 1.0F);
                                } else {
                                    pendingClose = () -> {
                                        onClose();
                                        onPick.accept(id);
                                        parent.rebuildInspector();
                                    };
                                }
                            }
                            ImGui.popID();
                        }
                    });
                }
                ImGui.popStyleVar();
            }
            ImGui.endChild();
            ImGui.popStyleColor();

            NpcImGui.gap(unit, 2.0F);
            float cancelW = 56.0F * unit;
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, listW - cancelW));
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
