package net.to0pa.npc_assembler.api.value;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.impl.block.ItemData;
import net.to0pa.npc_assembler.impl.block.Trade;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * An item and an amount, as a block's setting holds it: what {@link ValueType#ITEM} and {@link ValueType#BLOCK}
 * settings are. With {@link #data} it is that exact item, else any item with the id. The amount can exceed a stack.
 */
public final class ItemSpec {
    public static final int MAX_COUNT = 9999;

    public String id;
    public int count;
    public @Nullable CompoundTag data;

    public ItemSpec(String id, int count, @Nullable CompoundTag data) {
        this.id = id == null ? "" : id;
        this.count = clampCount(count);
        this.data = data;
    }

    /**
     * That exact item and amount; a plain item keeps only its id.
     */
    public static ItemSpec of(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag data = ItemData.isCustom(stack) ? ItemData.save(stack.copyWithCount(1), registries).orElse(null) : null;
        return new ItemSpec(ItemData.itemId(stack), stack.getCount(), data);
    }

    public static int clampCount(int count) {
        return Mth.clamp(count, 1, MAX_COUNT);
    }

    public void setId(String id) {
        this.id = id;
        if (data != null && !Trade.sameId(ItemData.itemId(data), id)) {
            data = null;
        }
    }

    public ItemStack stack(HolderLookup.Provider registries) {
        return stack(registries, 1);
    }

    public ItemStack stackWithCount(HolderLookup.Provider registries) {
        return stack(registries, count);
    }

    private ItemStack stack(HolderLookup.Provider registries, int amount) {
        ItemStack stack = ItemData.load(data, registries);
        if (stack.isEmpty()) {
            stack = Trade.item(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }
        if (!stack.isEmpty()) {
            stack.setCount(amount);
        }
        return stack;
    }

    public boolean matches(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) {
            return false;
        }
        if (data == null) {
            return Trade.item(id).map(stack::is).orElse(false);
        }
        ItemStack wanted = stack(registries);
        //? if >=1.21 {
        return ItemStack.isSameItemSameComponents(stack, wanted);
        //?} else {
        /*return ItemStack.isSameItemSameTags(stack, wanted);
         *///?}
    }

    public int countIn(Player player) {
        HolderLookup.Provider registries = player.level().registryAccess();
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (matches(stack, registries)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public boolean takeFrom(Player player) {
        if (countIn(player) < count) {
            return false;
        }
        HolderLookup.Provider registries = player.level().registryAccess();
        Inventory inventory = player.getInventory();
        int left = count;
        for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (matches(stack, registries)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        inventory.setChanged();
        return true;
    }

    // Returns false when nothing could be given (unknown or empty item).
    public boolean giveTo(Player player) {
        ItemStack one = stack(player.level().registryAccess());
        if (one.isEmpty()) {
            return false;
        }
        int left = count;
        while (left > 0) {
            int amount = Math.min(left, one.getMaxStackSize());
            ItemStack stack = one.copyWithCount(amount);
            left -= amount;
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
        player.getInventory().setChanged();
        return true;
    }

    public String name(HolderLookup.Provider registries) {
        ItemStack stack = stack(registries);
        return stack.isEmpty() ? id : stack.getHoverName().getString();
    }

    public static final Codec<ItemSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(spec -> spec.id),
            Codec.INT.optionalFieldOf("count", 1).forGetter(spec -> spec.count),
            ItemData.RAW_CODEC.optionalFieldOf("data").forGetter(spec -> Optional.ofNullable(spec.data))
    ).apply(instance, (id, count, data) -> new ItemSpec(id, count, data.orElse(null))));

    public static ItemSpec createDefault() {
        return new ItemSpec("minecraft:emerald", 1, null);
    }

    public ItemSpec copy() {
        return new ItemSpec(id, count, data == null ? null : data.copy());
    }
}
