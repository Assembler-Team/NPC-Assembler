package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21 {
import net.minecraft.core.component.DataComponents;
//?}
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Icons of blocks for the Block value block, including blocks that have no item (water, fire, portals...),
// which get a stand-in item named after the block.
@ApiStatus.Internal
final class BlockIcons {
    private BlockIcons() {}

    // Blocks whose pick-block item is missing or misleading: closest item that shows them.
    private static final Map<Block, Item> STAND_INS = Map.ofEntries(
            Map.entry(Blocks.WATER, Items.WATER_BUCKET),
            Map.entry(Blocks.LAVA, Items.LAVA_BUCKET),
            Map.entry(Blocks.POWDER_SNOW, Items.POWDER_SNOW_BUCKET),
            Map.entry(Blocks.BUBBLE_COLUMN, Items.WATER_BUCKET),
            Map.entry(Blocks.FIRE, Items.FLINT_AND_STEEL),
            Map.entry(Blocks.SOUL_FIRE, Items.FLINT_AND_STEEL),
            Map.entry(Blocks.NETHER_PORTAL, Items.OBSIDIAN),
            Map.entry(Blocks.END_PORTAL, Items.ENDER_EYE),
            Map.entry(Blocks.END_GATEWAY, Items.ENDER_PEARL),
            Map.entry(Blocks.MOVING_PISTON, Items.PISTON),
            Map.entry(Blocks.PISTON_HEAD, Items.PISTON),
            Map.entry(Blocks.FROSTED_ICE, Items.ICE),
            Map.entry(Blocks.WATER_CAULDRON, Items.CAULDRON),
            Map.entry(Blocks.LAVA_CAULDRON, Items.CAULDRON),
            Map.entry(Blocks.POWDER_SNOW_CAULDRON, Items.CAULDRON),
            Map.entry(Blocks.TALL_SEAGRASS, Items.SEAGRASS),
            Map.entry(Blocks.KELP_PLANT, Items.KELP),
            Map.entry(Blocks.CAVE_VINES_PLANT, Items.GLOW_BERRIES),
            Map.entry(Blocks.WEEPING_VINES_PLANT, Items.WEEPING_VINES),
            Map.entry(Blocks.TWISTING_VINES_PLANT, Items.TWISTING_VINES),
            Map.entry(Blocks.BAMBOO_SAPLING, Items.BAMBOO),
            Map.entry(Blocks.BIG_DRIPLEAF_STEM, Items.BIG_DRIPLEAF),
            Map.entry(Blocks.ATTACHED_MELON_STEM, Items.MELON_SEEDS),
            Map.entry(Blocks.ATTACHED_PUMPKIN_STEM, Items.PUMPKIN_SEEDS));

    // The item shown for a block that has none: a stand-in above, else its pick-block item
    // (potted plants show the plant, candle cakes the cake, modded blocks their own), else a barrier.
    private static Item standIn(Block block) {
        Item item = STAND_INS.get(block);
        if (item != null) {
            return item;
        }
        var level = Minecraft.getInstance().level;
        if (level != null) {
            try {
                ItemStack clone = block.getCloneItemStack(level, BlockPos.ZERO, block.defaultBlockState());
                if (!clone.isEmpty()) {
                    return clone.getItem();
                }
            } catch (RuntimeException ignored) {
                // some blocks read their block entity; fall back to the barrier
            }
        }
        return Items.BARRIER;
    }

    static @Nullable Block block(String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
        if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
            return null;
        }
        return BuiltInRegistries.BLOCK.get(key);
    }

    static boolean isBlock(String id) {
        return block(id) != null;
    }

    static String id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    // What shows a block: its item, else its stand-in item (a barrier when nothing fits), named after the block.
    static ItemStack icon(String id) {
        Block block = block(id);
        if (block == null) {
            return ItemStack.EMPTY;
        }
        Item item = block.asItem();
        if (item != Items.AIR) {
            return new ItemStack(item);
        }
        return named(new ItemStack(standIn(block)), block);
    }

    // The blocks that have no item (cave air and void air left out), as picker entries.
    static List<ItemStack> itemlessBlocks(Map<ItemStack, Block> entries) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.asItem() != Items.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR) {
                continue;
            }
            ItemStack stack = named(new ItemStack(standIn(block)), block);
            entries.put(stack, block);
            stacks.add(stack);
        }
        return stacks;
    }

    private static ItemStack named(ItemStack stack, Block block) {
        //? if >=1.21 {
        stack.set(DataComponents.CUSTOM_NAME, block.getName().withStyle(style -> style.withItalic(false)));
        //?} else {
        /*stack.setHoverName(block.getName().withStyle(style -> style.withItalic(false)));
        *///?}
        return stack;
    }
}
