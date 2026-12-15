package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The NPC places a block at the position, with the same block context as a player would have.
// The block is the chosen item, or the item in the NPC's hand (not used up). An occupied spot is skipped
// unless #replace is on (air, water, grass and other replaceable blocks are always replaced).
@ApiStatus.Internal
public final class PlaceBlock extends WorldBlock {
    // a Block value block can also name a block without an item (water, fire): it is then set as is
    public static final ExternalSetting<ItemSpec> BLOCK_SETTING =
            new ExternalSetting<>("block", "npc_assembler.editor.line.place_block", BlockValue.TYPE);
    public static final ExternalSetting<Boolean> HELD_SETTING =
            new ExternalSetting<>("use_held_item", "npc_assembler.editor.line.place_use_held", ValueType.BOOLEAN);
    public static final ExternalSetting<Boolean> REPLACE_SETTING =
            new ExternalSetting<>("replace", "npc_assembler.editor.line.place_replace", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS =
            worldSettings(HELD_SETTING, BLOCK_SETTING, REPLACE_SETTING);

    public final ItemSpec block;
    public boolean useHeldItem;
    public boolean replace;

    public PlaceBlock(String id, int x, int y, int z, ItemSpec block) {
        super(id, x, y, z);
        this.block = block;
    }

    public static PlaceBlock createDefault() {
        return new PlaceBlock(null, 0, 64, 0, new ItemSpec("minecraft:stone", 1, null));
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == BLOCK_SETTING) {
            return new ItemSpec(block.id, 1, block.data == null ? null : block.data.copy());
        } else if (setting == HELD_SETTING) {
            return useHeldItem;
        } else if (setting == REPLACE_SETTING) {
            return replace;
        }
        return super.ownValue(setting);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == BLOCK_SETTING && value instanceof ItemSpec item) {
            block.setId(item.id);
            block.data = item.data == null ? null : item.data.copy();
        } else if (setting == HELD_SETTING && value instanceof Boolean on) {
            useHeldItem = on;
        } else if (setting == REPLACE_SETTING && value instanceof Boolean on) {
            replace = on;
        } else {
            super.setOwnValue(setting, value);
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.PLACE_BLOCK;
    }

    /**
     * @param what       an item, or a block without one
     * @param useHeldItem place what the NPC holds instead
     * @param replace     whether a block already there is taken out
     */
    public record Placement(ItemSpec what, boolean useHeldItem, boolean replace) {}

    /**
     * Places a block, with what the NPC holds or with {@code what}: an item, or a block without one.
     */
    public static void place(BlockContext context, Position position, Options options, Placement placement) {
        ItemSpec what = placement.what();
        Action action = new Action(context, position, options);
        ServerLevel level = action.level;
        BlockPos pos = action.pos;
        if (!level.isLoaded(pos)) {
            return;
        }
        ItemStack stack;
        BlockState withoutItem = null;
        if (placement.useHeldItem()) {
            stack = heldItem(context).copyWithCount(1);
        } else {
            stack = what.stack(level.registryAccess()).copyWithCount(1);
            if (!(stack.getItem() instanceof BlockItem)) {
                // a block id from a Block value block: its item (wall torch -> torch), or the block itself
                Block named = namedBlock(what.id);
                if (named != null && named.asItem() instanceof BlockItem) {
                    stack = new ItemStack(named.asItem());
                } else if (named != null && !named.defaultBlockState().isAir()) {
                    withoutItem = named.defaultBlockState();
                }
            }
        }
        if (withoutItem == null && !(stack.getItem() instanceof BlockItem)) {
            return;
        }
        boolean occupied = !level.getBlockState(pos).canBeReplaced();
        if (occupied && !placement.replace()) {
            return;
        }
        if (action.restores) {
            action.rememberBlock(pos);
        }
        action.lookAndSwing(LOOK_TICKS);
        if (withoutItem != null) {
            level.setBlock(pos, withoutItem, Block.UPDATE_ALL); // no item to place it with (water, fire...)
            return;
        }
        ServerPlayer actor = actor(context, pos);
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPlaceContext placing = new BlockPlaceContext(actor, InteractionHand.MAIN_HAND, stack,
                hitOn(pos, sideFacing(context, pos)));
        if (occupied) {
            replaceWith(level, pos, actor, stack, placing, action.restores);
        } else {
            stack.useOn(placing); // through the stack, so the loader's block place event fires
        }
        actor.getInventory().clearContent();
    }

    // What a block id stands for, to be given to place().
    public static ItemSpec named(String blockId) {
        return new ItemSpec(blockId, 1, null);
    }

    // Takes the old block out without updating its neighbors, and puts it back if the new one can't be placed.
    private static void replaceWith(ServerLevel level, BlockPos pos, ServerPlayer actor, ItemStack stack,
                                    BlockPlaceContext placing, boolean restoring) {
        BlockState oldState = level.getBlockState(pos);
        CompoundTag oldData = blockEntityData(level, pos);
        List<ItemStack> contents = new ArrayList<>();
        if (level.getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                contents.add(container.getItem(slot).copy());
            }

            container.clearContent(); // or removing the block spills them before we know it can be replaced
        }

        int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), quietly);
        // a new context: what can be replaced is decided when it is made
        InteractionResult result = stack.useOn(new BlockPlaceContext(actor, placing.getHand(), stack,
                new BlockHitResult(placing.getClickLocation(), placing.getClickedFace(), pos, false)));
        if (!result.consumesAction()) {
            level.setBlock(pos, oldState, quietly);
            loadBlockEntityData(level, pos, oldData);
        } else if (!restoring) { // when restoring, the items come back with the block, so don't drop them too
            for (ItemStack item : contents) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), item);
            }
        }
    }

    private static @Nullable Block namedBlock(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.BLOCK.containsKey(key) ? BuiltInRegistries.BLOCK.get(key) : null;
    }

    public boolean isValid() {
        if (isExternal(HELD_SETTING.key()) || isExternal(BLOCK_SETTING.key())) {
            return true; // decided by value blocks when it runs
        }
        return useHeldItem || Trade.item(block.id).map(item -> item instanceof BlockItem).orElse(false);
    }

    @Override
    protected void write(ValueOutput output) {
        writeCommon(output);
        if (useHeldItem) {
            output.putBoolean("use_held_item", true);
        } else {
            output.store("block", ItemSpec.CODEC, block);
        }

        if (replace) {
            output.putBoolean("replace", true);
        }
    }

    static PlaceBlock read(String id, ValueInput input) {
        PlaceBlock block = new PlaceBlock(id, 0, 0, 0,
                input.read("block", ItemSpec.CODEC).orElseGet(() -> new ItemSpec("minecraft:stone", 1, null)));
        block.readCommon(input);
        block.useHeldItem = input.getBooleanOr("use_held_item", false);
        block.replace = input.getBooleanOr("replace", false);
        return block;
    }

    @Override
    public PlaceBlock copy() {
        PlaceBlock copy = copyCommon(new PlaceBlock(id, x, y, z, block.copy()));
        copy.useHeldItem = useHeldItem;
        copy.replace = replace;
        return copy;
    }
}
