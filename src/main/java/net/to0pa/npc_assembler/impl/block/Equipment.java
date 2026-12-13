package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

@ApiStatus.Internal
public final class Equipment {
    public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);

    private static final Codec<EquipmentSlot> SLOT_CODEC = Codec.STRING.comapFlatMap(
            Equipment::slotByName, EquipmentSlot::getName);

    public static final Codec<Equipment> CODEC = Codec.unboundedMap(SLOT_CODEC, ItemSpec.CODEC)
            .xmap(Equipment::new, Equipment::filledSlots);

    private final Map<EquipmentSlot, ItemSpec> items = new EnumMap<>(EquipmentSlot.class);

    public Equipment() {
        for (EquipmentSlot slot : SLOTS) {
            items.put(slot, emptySpec());
        }
    }

    private Equipment(Map<EquipmentSlot, ItemSpec> saved) {
        this();
        saved.forEach(this::set);
    }

    private static ItemSpec emptySpec() {
        return new ItemSpec("", 1, null);
    }

    private static DataResult<EquipmentSlot> slotByName(String name) {
        for (EquipmentSlot slot : SLOTS) {
            if (slot.getName().equals(name)) {
                return DataResult.success(slot);
            }
        }
        return DataResult.error(() -> "Unknown equipment slot: " + name);
    }

    public ItemSpec get(EquipmentSlot slot) {
        return items.get(slot);
    }

    public void set(EquipmentSlot slot, ItemSpec item) {
        if (SLOTS.contains(slot)) {
            items.put(slot, item);
        }
    }

    public static boolean isEmpty(ItemSpec item) {
        return item.id.isBlank();
    }

    public boolean isEmpty() {
        return items.values().stream().allMatch(Equipment::isEmpty);
    }

    public Optional<ItemSpec> firstItem() {
        return Stream.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                        EquipmentSlot.LEGS, EquipmentSlot.FEET)
                .map(items::get)
                .filter(item -> !isEmpty(item))
                .findFirst();
    }

    public int itemCount() {
        return (int) items.values().stream().filter(item -> !isEmpty(item)).count();
    }

    private Map<EquipmentSlot, ItemSpec> filledSlots() {
        Map<EquipmentSlot, ItemSpec> filled = new EnumMap<>(EquipmentSlot.class);
        items.forEach((slot, item) -> {
            if (!isEmpty(item)) {
                filled.put(slot, item);
            }
        });
        return filled;
    }

    public static Equipment of(LivingEntity entity) {
        HolderLookup.Provider registries = entity.level().registryAccess();
        Equipment equipment = new Equipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                equipment.set(slot, new ItemSpec(ItemData.itemId(stack), stack.getCount(),
                        ItemData.isCustom(stack) ? ItemData.save(stack.copyWithCount(1), registries).orElse(null) : null));
            }
        }
        return equipment;
    }

    public void applyTo(LivingEntity entity) {
        HolderLookup.Provider registries = entity.level().registryAccess();
        for (EquipmentSlot slot : SLOTS) {
            ItemSpec item = items.get(slot);
            ItemStack stack = isEmpty(item) ? ItemStack.EMPTY : item.stackWithCount(registries);
            if (!stack.isEmpty()) {
                stack.setCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
            }
            entity.setItemSlot(slot, stack);
        }
    }

    public void copyFrom(Equipment other) {
        for (EquipmentSlot slot : SLOTS) {
            items.put(slot, other.items.get(slot).copy());
        }
    }

    public Equipment copy() {
        Equipment copy = new Equipment();
        copy.copyFrom(this);
        return copy;
    }
}
