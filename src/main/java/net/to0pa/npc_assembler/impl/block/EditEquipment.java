package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Changes what the NPC wears. With #restoreAtEnd the old equipment comes back when the chat ends.
@ApiStatus.Internal
public final class EditEquipment extends Program {
    private static final String ORIGINAL_KEY = "npc_assembler:equipment_before_chat";

    // each slot can take an Item value block, on its own line
    // ...then a Number hole for its amount, on the same line
    private static final List<ExternalSetting<ItemSpec>> SLOT_SETTINGS = new ArrayList<>();
    private static final List<ExternalSetting<Double>> COUNT_SETTINGS = new ArrayList<>();
    public static final ExternalSetting<Boolean> RESTORE_SETTING =
            new ExternalSetting<>("restore_at_end", "npc_assembler.editor.line.equipment_restore", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = new ArrayList<>();

    static {
        for (EquipmentSlot slot : Equipment.SLOTS) {
            String key = "slot_" + slot.getName();
            String label = "npc_assembler.editor.equipment." + slot.getName();
            SLOT_SETTINGS.add(new ExternalSetting<>(key, label, ItemValue.TYPE));
            COUNT_SETTINGS.add(new ExternalSetting<>(key + "_count", label, ValueType.NUMBER, key));
            EXTERNAL_SETTINGS.add(SLOT_SETTINGS.get(SLOT_SETTINGS.size() - 1));
            EXTERNAL_SETTINGS.add(COUNT_SETTINGS.get(COUNT_SETTINGS.size() - 1));
        }
        EXTERNAL_SETTINGS.add(RESTORE_SETTING);
    }

    public static ExternalSetting<ItemSpec> slotSetting(EquipmentSlot slot) {
        return SLOT_SETTINGS.get(Equipment.SLOTS.indexOf(slot));
    }

    public static ExternalSetting<Double> countSetting(EquipmentSlot slot) {
        return COUNT_SETTINGS.get(Equipment.SLOTS.indexOf(slot));
    }

    public final Equipment equipment;
    public boolean restoreAtEnd;

    public EditEquipment(String id, Equipment equipment, boolean restoreAtEnd) {
        super(id);
        this.equipment = equipment;
        this.restoreAtEnd = restoreAtEnd;
    }

    public static EditEquipment createDefault() {
        return new EditEquipment(null, new Equipment(), false);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == RESTORE_SETTING) {
            return restoreAtEnd;
        }
        int index = SLOT_SETTINGS.indexOf(setting);
        if (index >= 0) {
            ItemSpec item = equipment.get(Equipment.SLOTS.get(index));
            return new ItemSpec(item.id, 1, item.data == null ? null : item.data.copy()); // the amount is its own setting
        }
        int count = COUNT_SETTINGS.indexOf(setting);
        return count < 0 ? null : (double) equipment.get(Equipment.SLOTS.get(count)).count;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == RESTORE_SETTING && value instanceof Boolean on) {
            restoreAtEnd = on;
        }
        int index = SLOT_SETTINGS.indexOf(setting);
        if (index >= 0 && value instanceof ItemSpec item) {
            ItemSpec own = equipment.get(Equipment.SLOTS.get(index));
            equipment.set(Equipment.SLOTS.get(index), new ItemSpec(item.id, own.count, item.data == null ? null : item.data.copy()));
        }
        int count = COUNT_SETTINGS.indexOf(setting);
        if (count >= 0 && value instanceof Double amount) {
            ItemSpec own = equipment.get(Equipment.SLOTS.get(count));
            own.count = ItemSpec.clampCount((int) Math.round(amount));
        }
    }

    /**
     * Dresses the NPC. A test always gives back what it wore once the dialog ends.
     */
    public static void equip(BlockContext context, LivingEntity npc, Equipment equipment) {
        if (context.isTest()) {
            equipUntilEnd(context, npc, equipment);
        } else {
            equipment.applyTo(npc);
        }
    }

    /**
     * Dresses the NPC until the dialog ends.
     */
    public static void equipUntilEnd(BlockContext context, LivingEntity npc, Equipment equipment) {
        context.data(ORIGINAL_KEY, () -> restoreWhenChatEnds(context, npc));
        equipment.applyTo(npc);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.EDIT_EQUIPMENT;
    }

    private static Equipment restoreWhenChatEnds(BlockContext context, LivingEntity npc) {
        Equipment original = Equipment.of(npc);
        context.onEnd(() -> original.applyTo(npc));
        return original;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("equipment", Equipment.CODEC, equipment);
        if (restoreAtEnd) {
            output.putBoolean("restore_at_end", true);
        }
    }

    static EditEquipment read(String id, ValueInput input) {
        return new EditEquipment(id, input.read("equipment", Equipment.CODEC).orElseGet(Equipment::new),
                input.getBooleanOr("restore_at_end", false));
    }

    @Override
    public EditEquipment copy() {
        return copyExternals(new EditEquipment(id, equipment.copy(), restoreAtEnd));
    }
}
