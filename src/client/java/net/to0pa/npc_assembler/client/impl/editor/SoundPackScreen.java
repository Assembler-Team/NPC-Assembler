package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle;
import com.macuguita.assembler_core.client.api.widget.ImGuiIcon;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.client.impl.SoundPackAudio;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@ApiStatus.Internal
public final class SoundPackScreen extends ImGuiScreen {
    private static final float CARD_W = 76.0F;
    private static final float CARD_H = 96.0F;
    private static final float GAP = 6.0F;
    private static final float ART = 64.0F;
    private static final float PLAY = 16.0F;
    private static final float BUTTON_H = 18.0F;
    private static final int PREVIEW_LETTERS = 28;

    private final EditorScreen parent;
    private final Consumer<String> onPick;
    private final NpcInfo info;
    private final String current;
    private final float typingSpeed;
    private final SmoothScroll scroll = SmoothScroll.create();
    private List<SoundPacks.SoundPack> packs = List.of();
    private SoundPacks.@Nullable SoundPack previewing;
    private float previewShown;
    private @Nullable Runnable pendingClose;

    public SoundPackScreen(EditorScreen parent, NpcInfo info, Consumer<String> onPick) {
        super(Component.translatable("npc_assembler.sound_pack_picker.title"));
        this.parent = parent;
        this.onPick = onPick;
        this.info = info;
        this.current = info.soundPack;
        this.typingSpeed = info.typingSpeed;
    }

    @Override
    protected void init() {
        packs = new ArrayList<>(SoundPacks.all());
        packs.add(SoundPacks.custom(info));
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

    private static String id(SoundPacks.SoundPack pack) {
        String id = pack.id().toString();
        return id.equals("npc_assembler:" + SoundPacks.CUSTOM) ? SoundPacks.CUSTOM : id;
    }

    private void preview(SoundPacks.SoundPack pack) {
        previewing = pack;
        previewShown = 0.0F;
        SoundPackAudio.typed(pack, -1, 0);
    }

    @Override
    public void tick() {
        if (previewing != null) {
            int before = (int) previewShown;
            previewShown += typingSpeed;
            int after = (int) previewShown;
            if (after >= PREVIEW_LETTERS) {
                previewing = null;
            } else {
                SoundPackAudio.typed(previewing, before, after);
            }
        }
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);

        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        int cols = Mth.clamp((int) ((displayW / unit - 56.0F + GAP) / (CARD_W + GAP)), 1, 5);
        int rows = Math.max(1, (packs.size() + cols - 1) / cols);
        float gridW = (cols * CARD_W + (cols - 1) * GAP + 10.0F) * unit;
        float contentH = (rows * CARD_H + (rows - 1) * GAP) * unit;
        float viewH = Mth.clamp(displayH - 80.0F * unit, CARD_H * 0.6F * unit, Math.max(CARD_H * unit, contentH));

        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        if (ImGuiPanel.LIGHT.begin("##sound_pack_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD))
                    .withColor(Theme.get().panelText & 0xFFFFFF)
                    .submit();
            ImGui.dummy(1.0F, 3.0F * unit);

            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
            if (ImGui.beginChild("##packs_grid", gridW, viewH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
                scroll.apply();
                ImDrawList drawList = ImGui.getWindowDrawList();
                ImGuiSprite normal = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_BLUE);
                ImGuiSprite hover = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_HOVER);
                ImGuiSprite selectedSprite = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_SELECTED);
                ImGuiSprite playBg = ImGuiSprite.of(ImGuiButtonStyle.ICON.normalSprite());
                ImGuiSprite playBgHover = ImGuiSprite.of(ImGuiButtonStyle.ICON.highlightedSprite());
                ImGuiSprite playGlyph = ImGuiSprite.of(ImGuiIcon.RIGHT.sprite());
                float cw = CARD_W * unit;
                float ch = CARD_H * unit;
                float gapPx = GAP * unit;
                float artPx = ART * unit;
                float playPx = PLAY * unit;

                for (int i = 0; i < packs.size(); i++) {
                    if (i % cols != 0) {
                        ImGui.sameLine(0.0F, gapPx);
                    }
                    SoundPacks.SoundPack pack = packs.get(i);
                    boolean isSelected = id(pack).equals(current);
                    float x = ImGui.getCursorScreenPosX();
                    float y = ImGui.getCursorScreenPosY();
                    float ax = x + (cw - artPx) / 2.0F;
                    float ay = y + 6.0F * unit;
                    float px = ax + artPx - playPx - 3.0F * unit;
                    float py = ay + 3.0F * unit;

                    ImGui.pushID(i);
                    boolean clicked = ImGui.invisibleButton("##pack", cw, ch);
                    boolean hovered = ImGui.isItemHovered();
                    float mx = ImGui.getMousePosX();
                    float my = ImGui.getMousePosY();
                    boolean onPlay = hovered && mx >= px && mx < px + playPx && my >= py && my < py + playPx;

                    if (ImGui.isItemVisible()) {
                        (isSelected ? selectedSprite : hovered ? hover : normal).draw(drawList, x, y, cw, ch);
                        drawList.addRectFilled(ax, ay, ax + artPx, ay + artPx, NpcImGui.colorU32(0x40000000));
                        float itemSize = 48.0F * unit;
                        ImGuiItems.draw(drawList, pack.icon().getDefaultInstance(), ax + (artPx - itemSize) / 2.0F,
                                ay + (artPx - itemSize) / 2.0F, itemSize);
                        boolean playing = previewing == pack;
                        (onPlay || playing ? playBgHover : playBg).draw(drawList, px, py, playPx, playPx);
                        playGlyph.draw(drawList, px, py, playPx, playPx);
                        ImGuiText name = ImGuiText.of(pack.name())
                                .withShadow()
                                .wrapped(cw - 4.0F * unit)
                                .centered();
                        name.draw(drawList, x + (cw - name.width()) / 2.0F, ay + artPx + 4.0F * unit);
                    }
                    if (onPlay) {
                        ImGuiWidgets.tooltip(Component.translatable("npc_assembler.sound_pack_picker.preview"));
                    }
                    if (clicked) {
                        if (onPlay) {
                            preview(pack);
                        } else {
                            String pickedId = id(pack);
                            pendingClose = () -> {
                                onClose();
                                onPick.accept(pickedId);
                                parent.rebuildInspector();
                            };
                        }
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
