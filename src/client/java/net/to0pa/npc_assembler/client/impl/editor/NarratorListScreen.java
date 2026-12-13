package net.to0pa.npc_assembler.client.impl.editor;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundNarrator;
import net.to0pa.npc_assembler.impl.server.Narrators;
import net.to0pa.npc_assembler.impl.server.NpcCommand;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;

// The Narrators screen, opened by the NPC Wand in Narrators mode: a big title, how to start a narrator, an Add button
// (which asks for the new narrator's id), then every narrator. Clicking one opens its editor; its pen renames it and
// its cross deletes it (both ask first, in the editor's popup). Narrators are dialogs with no entity, kept on the
// server (see Narrators).
@ApiStatus.Internal
public final class NarratorListScreen extends Screen {
    private static final int PANEL_W = 260;
    private static final int PAD = 10;
    private static final int ROW_H = 24;
    private static final int ROW_GAP = 3;
    private static final int BUTTON_H = 18;
    // the row's icons (pen, cross) at their texture's own size
    private static final int ICON = 16;
    private static final int ICON_GAP = 2;
    private static final ResourceLocation DELETE = NpcAssembler.id("textures/gui/editor/ui/icon_close.png");
    private static final ResourceLocation DELETE_HOVER = NpcAssembler.id("textures/gui/editor/ui/icon_close_hover.png");
    private static final ResourceLocation RENAME = NpcAssembler.id("textures/gui/editor/ui/icon_pen.png");
    private static final ResourceLocation RENAME_HOVER = NpcAssembler.id("textures/gui/editor/ui/icon_pen_hover.png");

    private List<String> ids;
    private String problem;
    private boolean adding;
    private String typed = "";
    // the delete warning or the rename box, over the screen
    private @Nullable Popup popup;
    private @Nullable EditBox idField;
    private @Nullable Button create;
    private List<FormattedCharSequence> subtitleLines = List.of();
    private int left;
    private int top;
    private int panelH;
    private int listTop;
    private int listH;
    private double scroll;
    private double targetScroll;
    private long lastFrame;

    public NarratorListScreen(List<String> ids, String problem) {
        super(Component.translatable("npc_assembler.narrators.title"));
        this.ids = List.copyOf(ids);
        this.problem = problem;
    }

    // the server's answer to Add or Delete
    public void update(List<String> ids, String problem) {
        this.ids = List.copyOf(ids);
        this.problem = problem;
        if (problem.isEmpty()) {
            adding = false;
            typed = "";
        }
        rebuildWidgets();
    }

    private List<FormattedCharSequence> buildSubtitle() {
        // the command in blue (one-word id without quotes, matching Brigadier's word() argument)
        Component command = Component.literal("/npc " + NpcCommand.NARRATOR_LITERAL + " <id>").withStyle(ChatFormatting.BLUE);
        return font.split(Component.translatable("npc_assembler.narrators.subtitle", command), PANEL_W - PAD * 2);
    }

    @Override
    protected void init() {
        subtitleLines = buildSubtitle();
        int headerH = Math.round(9 * EditorSkin.TITLE_SCALE) + 6 + subtitleLines.size() * font.lineHeight + 8;
        int addH = BUTTON_H + (!problem.isEmpty() ? font.lineHeight + 3 : 0) + 8;
        int rowsH = Math.max(ROW_H, ids.size() * (ROW_H + ROW_GAP) - ROW_GAP);
        int fixed = PAD + headerH + addH + PAD;
        listH = Math.min(rowsH, Math.max(ROW_H * 2, height - 40 - fixed));
        panelH = fixed + listH;
        left = (width - PANEL_W) / 2;
        top = (height - panelH) / 2;
        int addY = top + PAD + headerH;
        listTop = addY + addH;
        if (adding) {
            int createW = 60;
            int closeW = BUTTON_H;
            idField = new EditorSkin.Field(font, left + PAD, addY, PANEL_W - PAD * 2 - createW - closeW - 8, BUTTON_H,
                    Component.translatable("npc_assembler.narrators.id"));
            idField.setMaxLength(Narrators.MAX_ID_LENGTH);
            idField.setHint(Component.translatable("npc_assembler.narrators.id_hint").withStyle(ChatFormatting.DARK_GRAY));
            idField.setValue(typed);
            idField.setResponder(text -> {
                typed = text;
                create.active = Narrators.validId(text.trim());
            });
            addRenderableWidget(idField);
            create = addRenderableWidget(new EditorSkin.SkinnedButton("button_blue", left + PANEL_W - PAD - closeW - 4 - createW, addY - 1,
                    createW, BUTTON_H + 2, Component.translatable("npc_assembler.narrators.create"), button -> create()));
            create.active = Narrators.validId(typed.trim());
            addRenderableWidget(new EditorSkin.IconButton("close", left + PANEL_W - PAD - closeW, addY, closeW,
                    Component.translatable("gui.cancel"), button -> {
                        adding = false;
                        problem = "";
                        typed = "";
                        rebuildWidgets();
                    }));
            setInitialFocus(idField);
        } else {
            addRenderableWidget(new EditorSkin.SkinnedButton("button_blue", left + PAD, addY - 1, PANEL_W - PAD * 2, BUTTON_H + 2,
                    Component.translatable("npc_assembler.narrators.add"), button -> {
                        adding = true;
                        problem = "";
                        rebuildWidgets();
                    }));
        }
        targetScroll = Mth.clamp(targetScroll, 0, maxScroll());
        scroll = Mth.clamp(scroll, 0, maxScroll());
        if (popup != null) {
            popup.layout(font, width, height);
        }
    }

    private void showPopup(Popup next) {
        popup = next;
        setFocused(null);
        next.onClose(() -> popup = null);
        next.layout(font, width, height);
    }

    // the main editor's delete warning
    private void askDelete(String id) {
        showPopup(Popup.of(Component.translatable("npc_assembler.narrators.delete_confirm", id))
                .danger(Component.translatable("npc_assembler.editor.menu.delete"),
                        () -> ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.DELETE, id)))
                .button(Component.translatable("npc_assembler.editor.cancel"), null));
    }

    // like renaming pinned blocks in the editor
    private void askRename(String id) {
        Popup ask = Popup.of(Component.translatable("npc_assembler.narrators.rename")).input(id, Narrators.MAX_ID_LENGTH);
        ask.button(Component.translatable("npc_assembler.editor.pin_rename_confirm"), () -> {
                    String newId = ask.text().trim();
                    if (!newId.equals(id)) {
                        ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.RENAME, id, newId));
                    }
                })
                .button(Component.translatable("npc_assembler.editor.cancel"), null);
        showPopup(ask);
    }

    private void create() {
        String id = typed.trim();
        if (Narrators.validId(id)) {
            ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.CREATE, id));
        }
    }

    private int maxScroll() {
        int rowsH = ids.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        return Math.max(0, rowsH - listH);
    }

    private int rowY(int index) {
        return listTop + index * (ROW_H + ROW_GAP) - (int) Math.round(scroll);
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left + PAD || mouseX >= left + PANEL_W - PAD || mouseY < listTop || mouseY >= listTop + listH) {
            return -1;
        }
        for (int i = 0; i < ids.size(); i++) {
            int y = rowY(i);
            if (mouseY >= y && mouseY < y + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    private int deleteX() {
        return left + PANEL_W - PAD - 4 - ICON;
    }

    private int renameX() {
        return deleteX() - ICON_GAP - ICON;
    }

    private boolean onIcon(int iconX, int index, double mouseX, double mouseY) {
        int y = rowY(index) + (ROW_H - ICON) / 2;
        return mouseX >= iconX && mouseX < iconX + ICON && mouseY >= y && mouseY < y + ICON;
    }

    private boolean onDelete(int index, double mouseX, double mouseY) {
        return onIcon(deleteX(), index, mouseX, mouseY);
    }

    private boolean onRename(int index, double mouseX, double mouseY) {
        return onIcon(renameX(), index, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // the background (blur and dim) first, so it stays behind the panel
        //? if >=1.20.2 {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        //?} else {
        /*renderBackground(graphics);
        *///?}
        Theme theme = Theme.get();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 100);
        GuiUtil.setShadowFloorHere(graphics, 0.5F);
        graphics.pose().translate(0, 0, 1);
        GuiUtil.slicedShadowed(graphics, EditorSkin.PANEL, left, top, PANEL_W, panelH);
        int y = top + PAD;
        EditorSkin.drawTitle(graphics, font, title, left + PAD, y, theme.panelText);
        y += Math.round(9 * EditorSkin.TITLE_SCALE) + 6;
        for (FormattedCharSequence line : subtitleLines) {
            graphics.drawString(font, line, left + PAD, y, theme.panelText, false);
            y += font.lineHeight;
        }
        if (!problem.isEmpty()) {
            graphics.drawString(font, Component.translatable(problem, Narrators.MAX_ID_LENGTH), left + PAD,
                    listTop - 8 - font.lineHeight - 1, theme.colorWarning, false);
        }

        long now = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        scroll += (targetScroll - scroll) * (1 - Math.exp(-seconds * 18));
        if (Math.abs(targetScroll - scroll) < 0.5) {
            scroll = targetScroll;
        }
        if (ids.isEmpty()) {
            Component none = Component.translatable("npc_assembler.narrators.none").withStyle(ChatFormatting.ITALIC);
            graphics.drawString(font, none, left + (PANEL_W - font.width(none)) / 2, listTop + (ROW_H - 8) / 2, theme.panelText, false);
        }
        // nothing under a popup is hovered
        int hovered = popup == null ? rowAt(mouseX, mouseY) : -1;
        int rowW = PANEL_W - PAD * 2;
        graphics.enableScissor(left + PAD - 2, listTop, left + PANEL_W - PAD + 2, listTop + listH);
        for (int i = 0; i < ids.size(); i++) {
            int rowY = rowY(i);
            if (rowY + ROW_H <= listTop || rowY >= listTop + listH) {
                continue;
            }
            String id = ids.get(i);
            boolean deleteHovered = i == hovered && onDelete(i, mouseX, mouseY);
            boolean renameHovered = i == hovered && onRename(i, mouseX, mouseY);
            GuiUtil.slicedShadowed(graphics, i == hovered && !deleteHovered && !renameHovered ? EditorSkin.PANEL_HOVER : EditorSkin.PANEL_BLUE,
                    left + PAD, rowY, rowW, ROW_H);
            String fitted = font.plainSubstrByWidth(id, renameX() - (left + PAD + 6) - 4);
            graphics.drawString(font, fitted, left + PAD + 6, rowY + (ROW_H - 8) / 2, 0xFFFFFFFF, true);
            int iconY = rowY + (ROW_H - ICON) / 2;
            RenderSystem.enableBlend();
            graphics.blit(renameHovered ? RENAME_HOVER : RENAME, renameX(), iconY, 0, 0, ICON, ICON, ICON, ICON);
            graphics.blit(deleteHovered ? DELETE_HOVER : DELETE, deleteX(), iconY, 0, 0, ICON, ICON, ICON, ICON);
            RenderSystem.disableBlend();
        }
        graphics.disableScissor();
        int max = maxScroll();
        if (max > 0) {
            int trackX = left + PANEL_W - PAD + 3;
            int barH = Math.max(12, listH * listH / (listH + max));
            int barY = listTop + (int) Math.round((listH - barH) * scroll / max);
            graphics.fill(trackX, barY, trackX + 3, barY + barH, (theme.panelText & 0xFFFFFF) | 0xE0000000);
        }
        boolean underPopup = popup != null;
        super.render(graphics, underPopup ? -1000 : mouseX, underPopup ? -1000 : mouseY, partialTick);
        graphics.flush();
        if (hovered >= 0 && onDelete(hovered, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("npc_assembler.narrators.delete"), mouseX, mouseY);
        } else if (hovered >= 0 && onRename(hovered, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("npc_assembler.narrators.rename_tooltip"), mouseX, mouseY);
        }
        if (popup != null) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            popup.render(graphics, font, width, height, mouseX, mouseY, partialTick);
            graphics.flush();
            graphics.pose().popPose();
        }
        graphics.pose().popPose();
    }

    //? if >=1.20.2 {
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // drawn at the start of render instead: Screen.render would blur everything drawn before its widgets
    }
    //?}

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popup != null) {
            return popup.mouseClicked(mouseX, mouseY, button);
        }
        int index = rowAt(mouseX, mouseY);
        if (index >= 0 && button == 0) {
            String id = ids.get(index);
            if (onDelete(index, mouseX, mouseY)) {
                askDelete(id);
            } else if (onRename(index, mouseX, mouseY)) {
                askRename(id);
            } else {
                ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.EDIT, id));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (popup != null) {
            return popup.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (popup != null) {
            return popup.mouseReleased(mouseX, mouseY, button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return popup != null ? popup.charTyped(codePoint, modifiers) : super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popup != null) {
            return popup.keyPressed(keyCode, scanCode, modifiers);
        }
        if (adding && idField != null && idField.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            create();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    //? if >=1.20.2 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return scrollList(scrollY);
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return scrollList(delta);
    }
    *///?}

    private boolean scrollList(double amount) {
        if (popup != null) {
            return true;
        }
        targetScroll = Mth.clamp(targetScroll - Math.signum(amount) * (ROW_H + ROW_GAP), 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
