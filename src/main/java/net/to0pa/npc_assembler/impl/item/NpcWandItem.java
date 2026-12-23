package net.to0pa.npc_assembler.impl.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.server.DialogManager;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import net.to0pa.npc_assembler.impl.util.KeyText;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

//? if <1.21.9 {
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequins;
//?} else {
/*import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
*///?}
//? if >=1.21.2 {
/*import java.util.function.Consumer;
import net.minecraft.world.item.component.TooltipDisplay;
*///?} else {
import net.minecraft.world.InteractionResultHolder;
//?}
//? if >=1.21 {
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
//?}

// The mod's wand: the mode is changed with the modes key + wheel (see WandMode). Entity right-clicks route here from DialogManager.
@ApiStatus.Internal
public class NpcWandItem extends Item {
    private static final String MODE_KEY = "wand_mode";
    private static final String PICKED_KEY = "picked";
    //? if <1.21 {
    /*private static final String MODEL_DATA_KEY = "CustomModelData";
     *///?}

    public NpcWandItem(Properties properties) {
        super(properties);
    }

    public static WandMode mode(ItemStack stack) {
        return WandMode.byName(NbtAccess.string(ItemCustomData.read(stack), MODE_KEY)).orElse(WandMode.EDIT);
    }

    public static void setMode(ItemStack stack, WandMode mode) {
        CompoundTag data = ItemCustomData.read(stack);
        data.remove(PICKED_KEY);
        if (mode == WandMode.EDIT) {
            data.remove(MODE_KEY);
        } else {
            data.putString(MODE_KEY, mode.getSerializedName());
        }
        ItemCustomData.write(stack, data);
        writeModelData(stack, mode.modelData());
    }

    public static ItemStack withMode(ItemStack wand, WandMode mode) {
        ItemStack copy = wand.copy();
        setMode(copy, mode);
        return copy;
    }

    public static Optional<CompoundTag> picked(ItemStack stack) {
        CompoundTag data = ItemCustomData.read(stack);
        return NbtAccess.hasCompound(data, PICKED_KEY) ? Optional.of(NbtAccess.compound(data, PICKED_KEY)) : Optional.empty();
    }

    private static void setPicked(ItemStack stack, @Nullable CompoundTag picked) {
        CompoundTag data = ItemCustomData.read(stack);
        if (picked != null) {
            data.put(PICKED_KEY, picked);
        } else {
            data.remove(PICKED_KEY);
        }
        ItemCustomData.write(stack, data);
    }

    private static void writeModelData(ItemStack stack, int value) {
        //? if >=1.21.4 {
        /*if (value == 0) {
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) value), List.of(), List.of(), List.of()));
        }
        *///?} elif >=1.21 {
        if (value == 0) {
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(value));
        }
        //?} else {
        /*if (value == 0) {
            stack.removeTagKey(MODEL_DATA_KEY);
        } else {
            stack.getOrCreateTag().putInt(MODEL_DATA_KEY, value);
        }
        *///?}
    }

    public static void pickNpc(ServerPlayer player, ItemStack stack, Entity target) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        if (player.isShiftKeyDown()) {
            clear(player, stack);
            return;
        }
        NpcTool tool = mode(stack).tool();
        if (tool != null) {
            tool.pickNpc(player, target).ifPresent(data -> setPicked(stack, data));
        }
    }

    // Copy program mode: the first NPC right-clicked gives its program, every entity after that gets it pasted.
    public static void copyProgram(ServerPlayer player, ItemStack stack, Entity target) {
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return;
        }
        if (player.isShiftKeyDown()) {
            clear(player, stack);
            return;
        }
        Optional<CompoundTag> picked = picked(stack);
        if (picked.isPresent()) {
            CopyProgramTool.paste(player, target, picked.get());
        } else {
            CopyProgramTool.pick(player, target).ifPresent(data -> setPicked(stack, data));
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        WandMode mode = mode(context.getItemInHand());
        if (mode == WandMode.NARRATORS) {
            if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
                DialogManager.openNarrators(player);
            }
            return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        if (mode == WandMode.COPY_PROGRAM) {
            // blocks do nothing here. Consume the click so it does not fall through to use() and clear the program
            if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
                if (player.isShiftKeyDown()) {
                    clear(player, context.getItemInHand());
                } else {
                    String key = picked(context.getItemInHand()).isPresent() ? "item.npc_assembler.npc_wand.mode.copy_program.entity_only" : "npc_assembler.message.pick_npc_first";
                    player.displayClientMessage(Component.translatable(key, KeyText.icon("mouse_right")), true);
                }
            }
            return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        NpcTool tool = mode.tool();
        if (tool == null && mode != WandMode.SUMMON) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        if (!player.canUseGameMasterBlocks()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.no_permission"), true);
            return InteractionResult.CONSUME;
        }
        // stand in the clicked block when it can be walked through (grass, snow...), else on the clicked face
        BlockPos clicked = context.getClickedPos();
        BlockPos pos = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(context.getClickedFace());
        if (tool == null) {
            summonMannequin(player, serverLevel, pos);
            return InteractionResult.CONSUME;
        }
        if (player.isShiftKeyDown()) {
            clear(player, context.getItemInHand());
            return InteractionResult.CONSUME;
        }
        Optional<CompoundTag> picked = picked(context.getItemInHand());
        if (picked.isEmpty()) {
            player.displayClientMessage(Component.translatable("npc_assembler.message.pick_npc_first", KeyText.icon("mouse_right")), true);
            return InteractionResult.CONSUME;
        }
        tool.use(player, serverLevel, pos, picked.get());
        return InteractionResult.CONSUME;
    }

    private static void summonMannequin(ServerPlayer player, ServerLevel level, BlockPos pos) {
        //? if <1.21.9 {
        Optional<Mannequin> created = Optional.ofNullable(Mannequins.MANNEQUIN.get().create(level));
        //?} else {
        /*Optional<Mannequin> created = Optional.ofNullable(EntityType.MANNEQUIN.create(level, EntitySpawnReason.COMMAND));
         *///?}
        if (created.isEmpty()) {
            return;
        }
        Mannequin mannequin = created.get();
        Vec3 feet = NpcTool.feet(level, pos);
        float facePlayer = player.getYRot() + 180.0F;
        EntityAccess.snapTo(mannequin, feet, facePlayer);
        mannequin.setYHeadRot(facePlayer);
        mannequin.setYBodyRot(facePlayer);
        level.addFreshEntity(mannequin);
        player.displayClientMessage(Component.translatable("item.npc_assembler.npc_wand.mode.summon.done"), true);
    }

    //? if >=1.21.2 {
    /*@Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return useInAir(level, player, player.getItemInHand(hand));
    }
    *///?} else {
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return new InteractionResultHolder<>(useInAir(level, player, stack), stack);
    }
    //?}

    private static InteractionResult useInAir(Level level, Player player, ItemStack stack) {
        if (mode(stack) == WandMode.NARRATORS) {
            if (player instanceof ServerPlayer serverPlayer) {
                DialogManager.openNarrators(serverPlayer);
            }
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        if (picked(stack).isEmpty()) {
            return InteractionResult.PASS;
        }
        // right-clicking the air forgets the picked NPC. Shift + right-click does it too (see useOn and pickNpc)
        if (!level.isClientSide()) {
            clear(player, stack);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    private static void clear(Player player, ItemStack stack) {
        if (picked(stack).isEmpty()) {
            return;
        }
        setPicked(stack, null);
        player.displayClientMessage(Component.translatable("npc_assembler.message.npc_tool_cleared"), true);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return picked(stack).isPresent();
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.npc_assembler.npc_wand.named", Component.translatable(mode(stack).translationKey()));
    }

    //? if >=1.21.5 {
    /*@Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        List<Component> added = new ArrayList<>();
        addLines(stack, added);
        added.forEach(lines);
    }
    *///?} elif >=1.21 {
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        addLines(stack, lines);
    }
    //?} else {
    /*@Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        addLines(stack, lines);
    }
    *///?}

    private static void addLines(ItemStack stack, List<Component> lines) {
        lines.add(KeyText.translate(mode(stack).translationKey() + ".tip").withStyle(ChatFormatting.GRAY));
        picked(stack).ifPresent(data -> {
            lines.add(Component.translatable("item.npc_assembler.npc_wand.picked", NbtAccess.string(data, NpcTool.NAME_KEY)).withStyle(ChatFormatting.GOLD));
            lines.add(KeyText.translate("item.npc_assembler.npc_wand.clear").withStyle(ChatFormatting.DARK_GRAY));
        });
        lines.add(KeyText.translate("item.npc_assembler.npc_wand.change_mode").withStyle(ChatFormatting.DARK_GRAY));
    }
}
