package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.client.api.EditorSkinScreen;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.ItemData;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;

import java.util.EnumMap;
import java.util.Map;

// Edits the NPC's armor and held items: preview on the left, one row per slot on the right.
@ApiStatus.Internal
public final class EquipmentScreen extends Screen implements EditorSkinScreen {
    private static final int PAD = 8;
    private static final int PREVIEW_W = 84;
    private static final int ROW_H = 24;
    private static final int LABEL_W = 64;
    private static final int FIELD_W = 120;
    private static final int FIELD_H = 16;
    private static final int BUTTON_H = 18;

    private final EditorScreen parent;
    private final Equipment equipment;
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int rowsY;

    public EquipmentScreen(EditorScreen parent, Equipment equipment) {
        super(Component.translatable("npc_assembler.editor.equipment_title"));
        this.parent = parent;
        this.equipment = equipment;
    }

    @Override
    protected void init() {
        parent.init(minecraft, width, height); // the editor stays drawn behind
        panelW = PAD * 3 + PREVIEW_W + 18 + 4 + LABEL_W + FIELD_W;
        panelH = PAD + 12 + 6 + Equipment.SLOTS.size() * ROW_H + 4 + BUTTON_H + PAD;
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        rowsY = top + PAD + 12 + 6;
        int rowX = left + PAD * 2 + PREVIEW_W;
        HolderLookup.Provider registries = parent.registries();
        for (int i = 0; i < Equipment.SLOTS.size(); i++) {
            EquipmentSlot slot = Equipment.SLOTS.get(i);
            ItemSpec item = equipment.get(slot);
            int y = rowsY + i * ROW_H;
            addRenderableWidget(new EditorSkin.ItemSlot(rowX, y, Component.translatable("npc_assembler.editor.trade_pick"),
                    () -> shownStack(item, registries), () -> pickItem(item)));
            EditorSkin.Field field = new EditorSkin.Field(font, rowX + 22 + LABEL_W, y + 1, FIELD_W, FIELD_H,
                    Component.translatable("npc_assembler.editor.item_id"));
            field.setMaxLength(100);
            field.setValue(item.id);
            field.setCursorPosition(0);
            field.setHighlightPos(0);
            recolor(field, item);
            field.setResponder(text -> {
                item.setId(text.trim());
                recolor(field, item);
                parent.markEdited();
            });
            addRenderableWidget(field);
        }
        addRenderableWidget(new EditorSkin.SkinnedButton("button", left + panelW - PAD - 60, top + panelH - PAD - BUTTON_H,
                60, BUTTON_H, Component.translatable("gui.done"), button -> onClose()));
    }

    private static ItemStack shownStack(ItemSpec item, HolderLookup.Provider registries) {
        ItemStack stack = Equipment.isEmpty(item) ? ItemStack.EMPTY : item.stack(registries);
        return stack.isEmpty() && !Equipment.isEmpty(item) ? new ItemStack(Items.BARRIER) : stack;
    }

    private static void recolor(EditorSkin.Field field, ItemSpec item) {
        Theme theme = Theme.get();
        if (item.data != null) {
            field.setTextColor(theme.fieldTextCustom);
        } else if (Equipment.isEmpty(item) || Trade.item(item.id).isPresent()) {
            field.setTextColor(theme.fieldText);
        } else {
            field.setTextColor(theme.colorWarning);
        }
    }

    private void pickItem(ItemSpec item) {
        parent.openItemPicker(picked -> {
            parent.pushUndo();
            item.data = null;
            item.setId(ItemData.itemId(picked));
            if (ItemData.isCustom(picked)) {
                item.data = ItemData.save(picked.copyWithCount(1), parent.registries()).orElse(null);
            }
            item.count = ItemPickerScreen.lastPickFromInventory ? ItemSpec.clampCount(picked.getCount()) : 1;
            parent.markEdited();
            minecraft.setScreen(this); // the picker returns to the editor. Come back here instead
        });
    }

    //? if >=1.20.2 {
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // the editor is drawn behind instead
    }
    //?}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        parent.render(graphics, -1000, -1000, partialTick);
        graphics.flush();
        Theme theme = Theme.get();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        graphics.fill(0, 0, width, height, theme.popupShade);
        graphics.flush();
        GuiUtil.setShadowFloorHere(graphics, 0.5F);
        graphics.pose().translate(0, 0, 1);
        GuiUtil.slicedShadowed(graphics, EditorSkin.PANEL, left, top, panelW, panelH);
        graphics.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), left + PAD, top + PAD, theme.panelText, false);

        int previewX = left + PAD;
        int previewBottom = rowsY + Equipment.SLOTS.size() * ROW_H - 4;
        graphics.fill(previewX, rowsY, previewX + PREVIEW_W, previewBottom, 0x40000000);
        drawPreview(graphics, previewX, rowsY, previewX + PREVIEW_W, previewBottom, mouseX, mouseY);

        int labelX = left + PAD * 2 + PREVIEW_W + 22;
        for (int i = 0; i < Equipment.SLOTS.size(); i++) {
            Component name = Component.translatable("npc_assembler.editor.equipment." + Equipment.SLOTS.get(i).getName());
            graphics.drawString(font, name, labelX, rowsY + i * ROW_H + 5, theme.panelText, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.flush();
        graphics.pose().translate(0, 0, 100);
        EditorScreen.renderQueuedTooltip(graphics, font, mouseX, mouseY);
        graphics.flush();
        graphics.pose().popPose();
    }

    private void drawPreview(GuiGraphics graphics, int x1, int y1, int x2, int y2, int mouseX, int mouseY) {
        if (!(parent.npcEntity() instanceof LivingEntity npc)) {
            Component none = Component.translatable("npc_assembler.editor.equipment_no_preview");
            int textY = (y1 + y2) / 2 - 4;
            for (var line : font.split(none, x2 - x1 - 8)) {
                graphics.drawString(font, line, x1 + (x2 - x1 - font.width(line)) / 2, textY, 0xFFFFFFFF, true);
                textY += 10;
            }
            return;
        }
        Map<EquipmentSlot, ItemStack> worn = new EnumMap<>(EquipmentSlot.class);
        HolderLookup.Provider registries = parent.registries();
        for (EquipmentSlot slot : Equipment.SLOTS) {
            worn.put(slot, npc.getItemBySlot(slot));
            ItemSpec item = equipment.get(slot);
            npc.setItemSlot(slot, Equipment.isEmpty(item) ? ItemStack.EMPTY : item.stack(registries));
        }
        float height = Math.max(0.5F, npc.getBbHeight());
        float width = Math.max(0.3F, npc.getBbWidth());
        int scale = Math.max(2, (int) Math.min((y2 - y1) * 0.75F / height, (x2 - x1) * 0.6F / width));
        graphics.enableScissor(x1, y1, x2, y2);
        //? if >=1.21 {
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x1, y1, x2, y2, scale, 0.0625F, mouseX, mouseY, npc);
        //?} else {
        /*int feetY = (int) ((y1 + y2) / 2.0F + height * scale / 2.0F);
        int centerX = (x1 + x2) / 2;
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, centerX, feetY, scale,
                centerX - mouseX, feetY - height * scale * 0.8F - mouseY, npc);
        *///?}
        graphics.disableScissor();
        worn.forEach(npc::setItemSlot);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
        parent.rebuildInspector();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
