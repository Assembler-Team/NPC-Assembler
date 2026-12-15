package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.mod_assembler.client.api.ImGuiScaling;
import com.macuguita.mod_assembler.client.api.ImGuiScreen;
import com.macuguita.mod_assembler.client.api.anim.SmoothScroll;
import com.macuguita.mod_assembler.client.api.render.ImGuiSprite;
import com.macuguita.mod_assembler.client.api.render.ImGuiText;
import com.macuguita.mod_assembler.client.api.theme.ImGuiTheme;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButton;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButtonStyle;
import com.macuguita.mod_assembler.client.api.widget.ImGuiIcon;
import com.macuguita.mod_assembler.client.api.widget.ImGuiPanel;
import com.macuguita.mod_assembler.client.api.widget.ImGuiWidgets;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiKey;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundNarrator;
import net.to0pa.npc_assembler.impl.server.Narrators;
import net.to0pa.npc_assembler.impl.server.NpcAssemblerCommand;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;

// The Narrators screen, opened by the NPC Wand in Narrators mode.
@ApiStatus.Internal
public final class NarratorListScreen extends ImGuiScreen {
    private static final float PANEL_W = 260.0F;
    private static final float ROW_H = 24.0F;
    private static final float ROW_GAP = 3.0F;
    private static final float BUTTON_H = 18.0F;
    private static final float ICON = 16.0F;
    private static final float ICON_GAP = 2.0F;
    private static final String MODAL_DELETE = "Delete narrator?";
    private static final String MODAL_RENAME = "Rename narrator";

    private final SmoothScroll scroll = SmoothScroll.create();
    private final ImString newId = new ImString(Narrators.MAX_ID_LENGTH);
    private final ImString renameInput = new ImString(Narrators.MAX_ID_LENGTH);
    private List<String> ids;
    private String problem;
    private boolean adding;
    private @Nullable String pendingDelete;
    private @Nullable String pendingRename;
    private boolean openDeleteModal;
    private boolean openRenameModal;

    public NarratorListScreen(List<String> ids, String problem) {
        super(Component.translatable("npc_assembler.narrators.title"));
        this.ids = List.copyOf(ids);
        this.problem = problem;
    }

    public void update(List<String> ids, String problem) {
        this.ids = List.copyOf(ids);
        this.problem = problem;
        if (problem.isEmpty()) {
            adding = false;
            newId.set("");
        }
    }

    @Override
    public ImGuiTheme theme() {
        return NpcImGui.THEME;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderImGui() {
        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        float panelW = PANEL_W * unit;
        float contentW = panelW - 10.0F * unit;
        float maxListH = Math.max(ROW_H * 2.0F * unit, displayH - 130.0F * unit);
        float rowsH = Math.max(ROW_H, ids.size() * (ROW_H + ROW_GAP) - ROW_GAP) * unit;
        float listH = Math.min(rowsH, maxListH);

        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        ImGui.setNextWindowSize(panelW, 0.0F, ImGuiCond.Always);

        if (ImGuiPanel.LIGHT.begin("##narrators", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            ImGuiWidgets.title(title);

            Component command = Component.literal("/" + NpcAssemblerCommand.ROOT_LITERAL + " "
                    + NpcAssemblerCommand.NARRATOR_LITERAL + " <id>").withStyle(ChatFormatting.BLUE);
            ImGuiText.of(Component.translatable("npc_assembler.narrators.subtitle", command))
                    .withColor(Theme.get().panelText & 0xFFFFFF)
                    .wrapped(contentW)
                    .submit();

            ImGui.dummy(1.0F, 3.0F * unit);
            renderAddRow(unit, contentW);

            if (!problem.isEmpty()) {
                ImGuiText.of(Component.translatable(problem, Narrators.MAX_ID_LENGTH))
                        .withColor(Theme.get().colorWarning & 0xFFFFFF)
                        .wrapped(contentW)
                        .submit();
            }

            ImGui.dummy(1.0F, 3.0F * unit);
            renderList(unit, contentW, listH);

            if (openDeleteModal) {
                ImGui.openPopup(MODAL_DELETE);
                openDeleteModal = false;
            }
            if (openRenameModal) {
                ImGui.openPopup(MODAL_RENAME);
                openRenameModal = false;
            }
            renderDeleteModal(unit);
            renderRenameModal(unit);
        }
        ImGuiPanel.LIGHT.end();
    }

    private void renderAddRow(float unit, float contentW) {
        if (!adding) {
            if (ImGuiButton.of(Component.translatable("npc_assembler.narrators.add"))
                    .withStyle(ImGuiButtonStyle.PRIMARY)
                    .withSize(contentW, (BUTTON_H + 2.0F) * unit)
                    .submit()) {
                adding = true;
                problem = "";
            }
            return;
        }
        float createW = 60.0F * unit;
        float closeW = ICON * unit;
        float fieldW = Math.max(40.0F * unit, contentW - createW - closeW - 8.0F * unit);
        ImGui.setNextItemWidth(fieldW);
        ImGuiWidgets.textField("narrator_new_id", Component.translatable("npc_assembler.narrators.id_hint").getString(), newId);
        boolean enterCreate = ImGui.isItemFocused()
                && (ImGui.isKeyPressed(ImGuiKey.Enter, false) || ImGui.isKeyPressed(ImGuiKey.KeypadEnter, false));
        ImGui.sameLine();
        boolean valid = Narrators.validId(newId.get().trim());
        ImGui.beginDisabled(!valid);
        if (ImGuiButton.of(Component.translatable("npc_assembler.narrators.create"))
                .withStyle(ImGuiButtonStyle.PRIMARY)
                .withSize(createW, BUTTON_H * unit)
                .submit() || (enterCreate && valid)) {
            create();
        }
        ImGui.endDisabled();
        ImGui.sameLine();
        if (ImGuiWidgets.iconButton(ImGuiIcon.CLOSE, Component.translatable("gui.cancel"))) {
            adding = false;
            problem = "";
            newId.set("");
        }
    }

    private void renderList(float unit, float contentW, float listH) {
        ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
        if (ImGui.beginChild("##narrator_list", contentW, listH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
            scroll.apply();
            if (ids.isEmpty()) {
                ImGuiText none = ImGuiText.of(Component.translatable("npc_assembler.narrators.none").withStyle(ChatFormatting.ITALIC))
                        .withColor(Theme.get().panelText & 0xFFFFFF);
                ImGui.setCursorPosX(Math.max(0.0F, (ImGui.getContentRegionAvailX() - none.width()) / 2.0F));
                none.submit();
            } else {
                float rowW = ImGui.getContentRegionAvailX();
                float rowH = ROW_H * unit;
                float iconSize = ICON * unit;
                float iconGap = ICON_GAP * unit;
                ImDrawList drawList = ImGui.getWindowDrawList();
                ImGuiSprite normal = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_BLUE);
                ImGuiSprite hoveredSprite = ImGuiSprite.ofTexture(NpcImGui.TEX_PANEL_HOVER);

                for (int i = 0; i < ids.size(); i++) {
                    String id = ids.get(i);
                    float rx = ImGui.getCursorScreenPosX();
                    float ry = ImGui.getCursorScreenPosY();
                    float deleteX = rx + rowW - 4.0F * unit - iconSize;
                    float renameX = deleteX - iconGap - iconSize;
                    float iconY = ry + (rowH - iconSize) / 2.0F;

                    ImGui.pushID(i);
                    boolean rowClicked = ImGui.invisibleButton("##row", rowW, rowH);
                    boolean rowHovered = ImGui.isItemHovered();
                    float mx = ImGui.getMousePosX();
                    float my = ImGui.getMousePosY();
                    boolean onDelete = rowHovered && mx >= deleteX && mx < deleteX + iconSize && my >= iconY && my < iconY + iconSize;
                    boolean onRename = rowHovered && mx >= renameX && mx < renameX + iconSize && my >= iconY && my < iconY + iconSize;

                    if (ImGui.isItemVisible()) {
                        ImGuiSprite bg = rowHovered && !onDelete && !onRename ? hoveredSprite : normal;
                        NpcImGui.drawShadowed(drawList, bg, rx, ry, rowW, rowH);
                        float nameMaxW = Math.max(10.0F * unit, renameX - (rx + 6.0F * unit) - 4.0F * unit);
                        ImGuiText.of(Component.literal(id))
                                .withShadow()
                                .scrolling(nameMaxW)
                                .draw(drawList, rx + 6.0F * unit, ry + (rowH - 8.0F * unit) / 2.0F);
                        ImGuiSprite.of(ImGuiIcon.PEN.sprite())
                                .withColor(onRename ? 0xFFFFAA : 0xFFFFFF)
                                .draw(drawList, renameX, iconY, iconSize, iconSize);
                        ImGuiSprite.of(ImGuiIcon.CLOSE.sprite())
                                .withColor(onDelete ? 0xFF7070 : 0xFFFFFF)
                                .draw(drawList, deleteX, iconY, iconSize, iconSize);
                    }
                    if (onDelete) {
                        ImGuiWidgets.tooltip(Component.translatable("npc_assembler.narrators.delete"));
                    } else if (onRename) {
                        ImGuiWidgets.tooltip(Component.translatable("npc_assembler.narrators.rename_tooltip"));
                    }
                    if (rowClicked) {
                        if (onDelete) {
                            pendingDelete = id;
                            openDeleteModal = true;
                        } else if (onRename) {
                            pendingRename = id;
                            renameInput.set(id);
                            openRenameModal = true;
                        } else {
                            ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.EDIT, id));
                        }
                    }
                    ImGui.popID();
                }
            }
        }
        ImGui.endChild();
        ImGui.popStyleColor();
    }

    private void renderDeleteModal(float unit) {
        if (!ImGuiPanel.MENU.beginModal(MODAL_DELETE)) {
            return;
        }
        if (pendingDelete != null) {
            ImGuiText.of(Component.translatable("npc_assembler.narrators.delete_confirm", pendingDelete))
                    .wrapped(200.0F * unit)
                    .submit();
            ImGui.dummy(1.0F, 4.0F * unit);
            float bw = 96.0F * unit;
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.menu.delete"))
                    .withStyle(ImGuiButtonStyle.DANGER)
                    .withSize(bw, BUTTON_H * unit)
                    .submit()) {
                ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.DELETE, pendingDelete));
                pendingDelete = null;
                ImGui.closeCurrentPopup();
            }
            ImGui.sameLine();
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.cancel"))
                    .withSize(bw, BUTTON_H * unit)
                    .submit()) {
                pendingDelete = null;
                ImGui.closeCurrentPopup();
            }
        }
        ImGuiPanel.MENU.endModal();
    }

    private void renderRenameModal(float unit) {
        if (!ImGuiPanel.MENU.beginModal(MODAL_RENAME)) {
            return;
        }
        if (pendingRename != null) {
            ImGuiWidgets.label(Component.translatable("npc_assembler.narrators.rename"));
            ImGui.setNextItemWidth(196.0F * unit);
            ImGuiWidgets.textField("narrator_rename", renameInput);
            boolean enter = ImGui.isItemFocused()
                    && (ImGui.isKeyPressed(ImGuiKey.Enter, false) || ImGui.isKeyPressed(ImGuiKey.KeypadEnter, false));
            ImGui.dummy(1.0F, 4.0F * unit);
            float bw = 96.0F * unit;
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.pin_rename_confirm"))
                    .withStyle(ImGuiButtonStyle.PRIMARY)
                    .withSize(bw, BUTTON_H * unit)
                    .submit() || enter) {
                String renamed = renameInput.get().trim();
                if (!renamed.equals(pendingRename)) {
                    ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.RENAME, pendingRename, renamed));
                }
                pendingRename = null;
                ImGui.closeCurrentPopup();
            }
            ImGui.sameLine();
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.cancel"))
                    .withSize(bw, BUTTON_H * unit)
                    .submit()) {
                pendingRename = null;
                ImGui.closeCurrentPopup();
            }
        }
        ImGuiPanel.MENU.endModal();
    }

    private void create() {
        String id = newId.get().trim();
        if (Narrators.validId(id)) {
            ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.CREATE, id));
        }
    }
}
