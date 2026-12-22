package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.render.ImGuiEntityView;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.ItemData;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

// Edits the NPC's armor and held items: live entity preview on the left, one row per slot on the right.
@ApiStatus.Internal
public final class EquipmentScreen extends ImGuiScreen implements NpcImGui.Backdrop {
    private static final float PREVIEW_W = 84.0F;
    private static final float ROW_H = 24.0F;
    private static final float LABEL_W = 64.0F;
    private static final float FIELD_W = 120.0F;
    private static final float BUTTON_H = 18.0F;

    private final EditorScreen parent;
    private final Equipment equipment;
    private final Map<EquipmentSlot, ImString> fields = new EnumMap<>(EquipmentSlot.class);
    private @Nullable Runnable pendingAction;

    public EquipmentScreen(EditorScreen parent, Equipment equipment) {
        super(Component.translatable("npc_assembler.editor.equipment_title"));
        this.parent = parent;
        this.equipment = equipment;
        for (EquipmentSlot slot : Equipment.SLOTS) {
            fields.put(slot, new ImString(equipment.get(slot).id, 100));
        }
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
    public void renderImGuiBackdrop() {
        renderPanel(false);
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);
        renderPanel(true);

        if (pendingAction != null) {
            Runnable action = pendingAction;
            pendingAction = null;
            action.run();
        }
    }

    private void renderPanel(boolean interactive) {
        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);

        int flags = ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove;
        if (!interactive) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        if (ImGuiPanel.LIGHT.begin("##equipment", flags)) {
            int panelText = Theme.get().panelText & 0xFFFFFF;
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD)).withColor(panelText).submit();
            ImGui.dummy(1.0F, 4.0F * unit);

            float previewW = PREVIEW_W * unit;
            float previewH = (Equipment.SLOTS.size() * ROW_H - 4.0F) * unit;
            float previewX = ImGui.getCursorScreenPosX();
            float previewY = ImGui.getCursorScreenPosY();
            ImGui.dummy(previewW, previewH);
            drawPreview(ImGui.getWindowDrawList(), previewX, previewY, previewW, previewH);

            ImGui.sameLine(0.0F, 8.0F * unit);
            ImGui.beginGroup();
            HolderLookup.Provider registries = parent.registries();
            for (EquipmentSlot slot : Equipment.SLOTS) {
                ItemSpec item = equipment.get(slot);
                ImString field = fields.get(slot);
                if (!field.get().equals(item.id) && !ImGui.isAnyItemActive()) {
                    field.set(item.id);
                }
                ImGui.pushID(slot.getName());
                if (ImGuiWidgets.itemSlot("slot", shownStack(item, registries)) && interactive) {
                    pendingAction = () -> pickItem(item, field);
                }
                ImGui.sameLine(0.0F, 4.0F * unit);
                float labelStartX = ImGui.getCursorPosX();
                ImGuiText.of(Component.translatable("npc_assembler.editor.equipment." + slot.getName()))
                        .withColor(panelText)
                        .submit();
                ImGui.sameLine();
                ImGui.setCursorPosX(labelStartX + LABEL_W * unit);
                ImGui.setNextItemWidth(FIELD_W * unit);
                int textColor = fieldColor(item);
                TextFields.nextColor(textColor);
                if (TextFields.field("id", field) && interactive) {
                    item.setId(field.get().trim());
                    parent.markEdited();
                }
                ImGui.popID();
            }
            ImGui.endGroup();

            ImGui.dummy(1.0F, 4.0F * unit);
            float doneW = 60.0F * unit;
            float totalW = ImGui.getContentRegionAvailX();
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, totalW - doneW));
            if (ImGuiButton.of(Component.translatable("gui.done")).withSize(doneW, BUTTON_H * unit).submit() && interactive) {
                pendingAction = this::onClose;
            }
        }
        ImGuiPanel.LIGHT.end();
    }

    private static int fieldColor(ItemSpec item) {
        Theme theme = Theme.get();
        if (item.data != null) {
            return theme.fieldTextCustom;
        }
        if (Equipment.isEmpty(item) || Trade.item(item.id).isPresent()) {
            return theme.fieldText;
        }
        return theme.colorWarning;
    }

    private static ItemStack shownStack(ItemSpec item, HolderLookup.Provider registries) {
        ItemStack stack = Equipment.isEmpty(item) ? ItemStack.EMPTY : item.stack(registries);
        return stack.isEmpty() && !Equipment.isEmpty(item) ? new ItemStack(Items.BARRIER) : stack;
    }

    private void pickItem(ItemSpec item, ImString field) {
        parent.openItemPicker(picked -> {
            parent.pushUndo();
            item.data = null;
            item.setId(ItemData.itemId(picked));
            if (ItemData.isCustom(picked)) {
                item.data = ItemData.save(picked.copyWithCount(1), parent.registries()).orElse(null);
            }
            item.count = ItemPickerScreen.lastPickFromInventory ? ItemSpec.clampCount(picked.getCount()) : 1;
            field.set(item.id);
            parent.markEdited();
            if (minecraft != null) {
                minecraft.setScreen(this);
            }
        });
    }

    private void drawPreview(ImDrawList drawList, float x, float y, float width, float height) {
        drawList.addRectFilled(x, y, x + width, y + height, NpcImGui.colorU32(0x40000000));
        if (!(parent.npcEntity() instanceof LivingEntity npc)) {
            ImGuiText none = ImGuiText.of(Component.translatable("npc_assembler.editor.equipment_no_preview"))
                    .withShadow()
                    .wrapped(Math.max(10.0F, width - 8.0F * ImGuiScaling.guiPixel()))
                    .centered();
            none.draw(drawList, x + (width - none.width()) / 2.0F, y + (height - none.height()) / 2.0F);
            return;
        }
        Map<EquipmentSlot, ItemStack> worn = new EnumMap<>(EquipmentSlot.class);
        HolderLookup.Provider registries = parent.registries();
        for (EquipmentSlot slot : Equipment.SLOTS) {
            worn.put(slot, npc.getItemBySlot(slot));
            ItemSpec item = equipment.get(slot);
            npc.setItemSlot(slot, Equipment.isEmpty(item) ? ItemStack.EMPTY : item.stack(registries));
        }
        try {
            ImGuiEntityView.of(npc)
                    .lookingAt(ImGui.getMousePosX(), ImGui.getMousePosY())
                    .draw(drawList, x, y, width, height);
        } finally {
            worn.forEach(npc::setItemSlot);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
        parent.rebuildInspector();
    }
}
