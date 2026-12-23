package net.to0pa.npc_assembler.impl.block;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.server.WorldRestores;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
//? if >=1.21.6 {
/*import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
*///?}
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Base of the World blocks (World interaction, Place block, Destroy block): the NPC acts on the block at
 * {@link #x} {@link #y} {@link #z} (relative to the NPC's home when the program uses relative positions).
 * <p>
 * With {@link #lookAndSwing} on the NPC turns to the block and swings its arm. With {@link #restore},
 * everything the block changed (blocks, the NPC's hand and where it looks) goes back to how it was before,
 * {@link #restoreDelay} seconds or ticks after the chat ends. Tests from the editor always restore.
 * The clicks, placing and breaking go through the loader's fake player, holding the NPC's item.
 */
@ApiStatus.Internal
public abstract class WorldBlock extends Program {
    public static final GameProfile FAKE_PLAYER_PROFILE = new GameProfile(
            UUID.fromString("6e70635f-6173-4d62-8c65-725f776f726c"), "[NPC Assembler]");
    // How long the NPC keeps looking at the block after acting on it, before its normal look takes over
    static final int LOOK_TICKS = 20;
    private static final String RESTORE_KEY = "npc_assembler:world_restore";
    private static final int RESTORE_RETRY_TICKS = 20;

    public int x;
    public int y;
    public int z;
    public boolean lookAndSwing = true;
    public boolean restore;
    public int restoreDelay;
    public Wait.Unit restoreUnit = Wait.Unit.SECONDS;

    // The settings every World block can turn external. x, y and z share the "Position" line,
    // the revert delay and its unit the "Revert after" line (like Wait's time).
    public static final ExternalSetting<Double> X_SETTING =
            ExternalSetting.coordinate("x", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.X);
    public static final ExternalSetting<Double> Y_SETTING =
            ExternalSetting.coordinate("y", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Y);
    public static final ExternalSetting<Double> Z_SETTING =
            ExternalSetting.coordinate("z", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Z);
    public static final ExternalSetting<Boolean> LOOK_SETTING =
            new ExternalSetting<>("look_and_swing", "npc_assembler.editor.line.world_look_swing", ValueType.BOOLEAN);
    public static final ExternalSetting<Boolean> RESTORE_SETTING =
            new ExternalSetting<>("restore", "npc_assembler.editor.line.world_restore", ValueType.BOOLEAN);
    public static final ExternalSetting<Double> DELAY_SETTING =
            new ExternalSetting<>("restore_delay", "npc_assembler.editor.line.world_restore_delay", ValueType.NUMBER, "restore_delay");
    public static final ExternalSetting<String> UNIT_SETTING =
            new ExternalSetting<>("restore_unit", "npc_assembler.editor.line.world_restore_delay", ValueType.TEXT, "restore_delay");

    protected WorldBlock(String id, int x, int y, int z) {
        super(id);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * A position as a program gives it: relative to the NPC's home when the program uses relative positions.
     */
    public record Position(double x, double y, double z) {
        public BlockPos resolve(BlockContext context) {
            return context.program().info.resolve(toCoordinate(x), toCoordinate(y), toCoordinate(z),
                    context.source().blockPosition());
        }
    }

    /**
     * @param lookAndSwing whether the NPC turns to the block and swings its arm
     * @param restore      whether it is all undone once the dialog ends
     * @param restoreDelay how many ticks after that
     */
    public record Options(boolean lookAndSwing, boolean restore, int restoreDelay) {}

    private record Undo(int delayTicks, Runnable action) {}

    /**
     * The block's own settings that can be turned external, then the shared ones (position first).
     */
    protected static List<ExternalSetting<?>> worldSettings(ExternalSetting<?>... own) {
        List<ExternalSetting<?>> settings = new ArrayList<>(List.of(X_SETTING, Y_SETTING, Z_SETTING));
        settings.addAll(List.of(own));
        settings.addAll(List.of(LOOK_SETTING, RESTORE_SETTING, DELAY_SETTING, UNIT_SETTING));
        return List.copyOf(settings);
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == X_SETTING) {
            return (double) x;
        } else if (setting == Y_SETTING) {
            return (double) y;
        } else if (setting == Z_SETTING) {
            return (double) z;
        } else if (setting == LOOK_SETTING) {
            return lookAndSwing;
        } else if (setting == RESTORE_SETTING) {
            return restore;
        } else if (setting == DELAY_SETTING) {
            return (double) restoreDelay;
        } else if (setting == UNIT_SETTING) {
            return restoreUnit.getSerializedName();
        }
        return null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (value instanceof Double number) {
            if (setting == X_SETTING) {
                x = toCoordinate(number);
            } else if (setting == Y_SETTING) {
                y = toCoordinate(number);
            } else if (setting == Z_SETTING) {
                z = toCoordinate(number);
            } else if (setting == DELAY_SETTING) {
                restoreDelay = Wait.clampAmount(number);
            }
        } else if (value instanceof Boolean on) {
            if (setting == LOOK_SETTING) {
                lookAndSwing = on;
            } else if (setting == RESTORE_SETTING) {
                restore = on;
            }
        } else if (setting == UNIT_SETTING && value instanceof String unit) {
            restoreUnit = Wait.Unit.fromText(unit);
        }
    }

    public static int toCoordinate(double number) {
        return Double.isNaN(number) ? 0 : (int) Math.round(Mth.clamp(number, -30_000_000, 30_000_000));
    }

    protected final void writeCommon(ValueOutput output) {
        output.store("pos", BlockPos.CODEC, new BlockPos(x, y, z));
        if (!lookAndSwing) {
            output.putBoolean("look_and_swing", false);
        }

        if (restore) {
            output.putBoolean("restore", true);
            if (restoreDelay != 0) {
                output.putInt("restore_delay", restoreDelay);
            }

            if (restoreUnit != Wait.Unit.SECONDS) {
                output.store("restore_unit", Wait.Unit.CODEC, restoreUnit);
            }
        }
    }

    protected final void readCommon(ValueInput input) {
        BlockPos pos = input.read("pos", BlockPos.CODEC).orElse(BlockPos.ZERO);
        x = pos.getX();
        y = pos.getY();
        z = pos.getZ();
        lookAndSwing = input.getBooleanOr("look_and_swing", true);
        restore = input.getBooleanOr("restore", false);
        restoreDelay = Wait.clampAmount(input.getIntOr("restore_delay", 0));
        restoreUnit = input.read("restore_unit", Wait.Unit.CODEC).orElse(Wait.Unit.SECONDS);
    }

    protected final <T extends WorldBlock> T copyCommon(T copy) {
        copy.lookAndSwing = lookAndSwing;
        copy.restore = restore;
        copy.restoreDelay = restoreDelay;
        copy.restoreUnit = restoreUnit;
        return copyExternals(copy);
    }

    protected static void swing(@Nullable Entity npc) {
        if (npc instanceof LivingEntity living) {
            living.swing(InteractionHand.MAIN_HAND, true);
        }
    }

    // The side of the block that faces the NPC (or the player when testing without one).
    protected static Direction sideFacing(BlockContext context, BlockPos pos) {
        Vec3 eye = context.source().getEyePosition();
        Vec3 center = Vec3.atCenterOf(pos);
        //~ if >=1.21.2 'getNearest' -> 'getApproximateNearest'
        return Direction.getNearest(eye.x - center.x, eye.y - center.y, eye.z - center.z);
    }

    protected static BlockHitResult hitOn(BlockPos pos, Direction side) {
        return new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false);
    }

    /**
     * The loader's fake player, standing where the NPC stands, aiming at {@code pos} and holding a copy of
     * the NPC's main hand item. Its inventory is emptied first, and it is in survival whatever the server's
     * default game mode is.
     */
    protected static ServerPlayer actor(BlockContext context, BlockPos pos) {
        ServerPlayer actor = Platform.INSTANCE.fakePlayer(context.level(), FAKE_PLAYER_PROFILE);
        Entity source = context.source();
        Vec3 eye = source.getEyePosition();
        Vec3 center = Vec3.atCenterOf(pos);
        double dx = center.x - eye.x;
        double dy = center.y - eye.y;
        double dz = center.z - eye.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        EntityAccess.snapTo(actor, source.position(), yaw, pitch);
        actor.setYHeadRot(yaw);
        actor.setOnGround(true);
        actor.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        actor.getInventory().clearContent();
        actor.setItemInHand(InteractionHand.MAIN_HAND, heldItem(context).copy());
        return actor;
    }

    protected static ItemStack heldItem(BlockContext context) {
        return context.npc() instanceof LivingEntity living ? living.getMainHandItem() : ItemStack.EMPTY;
    }

    // Gives the NPC what the fake player holds after acting (a used up or changed item), then empties it.
    protected static void giveBack(BlockContext context, ServerPlayer actor) {
        if (context.npc() instanceof LivingEntity living) {
            living.setItemSlot(EquipmentSlot.MAINHAND, actor.getMainHandItem().copy());
        }

        actor.getInventory().clearContent();
    }

    private static void restoreBlock(ServerLevel level, BlockPos pos, BlockState state, @Nullable CompoundTag data) {
        if (!level.isLoaded(pos)) {
            // wait for the chunk instead of forcing it to load
            WorldRestores.schedule(RESTORE_RETRY_TICKS, () -> restoreBlock(level, pos, state, data));
            return;
        }

        level.setBlock(pos, state, Block.UPDATE_ALL);
        loadBlockEntityData(level, pos, data);
    }

    // The data of the block entity at pos, or null when there is none.
    protected static @Nullable CompoundTag blockEntityData(ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null ? saveBlockEntity(blockEntity, level) : null;
    }

    protected static void loadBlockEntityData(ServerLevel level, BlockPos pos, @Nullable CompoundTag data) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (data == null || blockEntity == null) {
            return;
        }

        loadBlockEntity(blockEntity, data, level);
        blockEntity.setChanged();
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
    }

    private static CompoundTag saveBlockEntity(BlockEntity blockEntity, ServerLevel level) {
        //? if >=1.21 {
        return blockEntity.saveWithFullMetadata(level.registryAccess());
        //?} else {
        /*return blockEntity.saveWithFullMetadata();
         *///?}
    }

    private static void loadBlockEntity(BlockEntity blockEntity, CompoundTag data, ServerLevel level) {
        //? if >=1.21.6 {
        /*blockEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        *///?} elif >=1.21 {
        blockEntity.loadWithComponents(data, level.registryAccess());
        //?} else {
        /*blockEntity.load(data);
         *///?}
    }

    /**
     * One use of a World block while the program runs.
     */
    protected static final class Action {
        final BlockContext context;
        final ServerLevel level;
        final BlockPos pos;
        final boolean looksAndSwings;
        // tests from the editor always restore
        final boolean restores;
        private final int restoreDelay;

        Action(BlockContext context, Position position, Options options) {
            this.context = context;
            this.level = context.level();
            this.pos = position.resolve(context);
            this.looksAndSwings = options.lookAndSwing();
            this.restores = options.restore() || context.isTest();
            this.restoreDelay = options.restoreDelay();
        }

        /**
         * Turns the NPC to the block and swings its arm, keeping it looking there for {@code lookTicks} ticks.
         * Remembers where it looked first when restoring.
         */
        void lookAndSwing(int lookTicks) {
            Entity npc = context.npc();
            if (!looksAndSwings || npc == null) {
                return;
            }
            if (restores) {
                rememberRotation(npc);
            }
            NpcBehavior.lookAt(npc, Vec3.atCenterOf(pos), lookTicks);
            swing(npc);
        }

        // Remembers the block at a position (and its block entity data) to put it back when restoring.
        void rememberBlock(BlockPos position) {
            ServerLevel level = this.level;
            BlockPos at = position.immutable();
            BlockState state = level.getBlockState(at);
            CompoundTag data = blockEntityData(level, at);
            onRestore(() -> restoreBlock(level, at, state, data));
        }

        void rememberHeldItem() {
            if (context.npc() instanceof LivingEntity living) {
                ItemStack held = living.getMainHandItem().copy();
                onRestore(() -> {
                    if (!living.isRemoved()) {
                        living.setItemSlot(EquipmentSlot.MAINHAND, held.copy());
                    }
                });
            }
        }

        private void rememberRotation(Entity npc) {
            float yRot = npc.getYRot();
            float xRot = npc.getXRot();
            float headRot = npc.getYHeadRot();
            float bodyRot = npc instanceof LivingEntity living ? living.yBodyRot : yRot;
            Rotations headPose = npc instanceof ArmorStand stand ? stand.getHeadPose() : null;
            onRestore(() -> {
                if (npc.isRemoved()) {
                    return;
                }
                NpcBehavior.stopLookingAt(npc);
                npc.setYRot(yRot);
                npc.setXRot(xRot);
                npc.setYHeadRot(headRot);
                if (npc instanceof LivingEntity living) {
                    living.setYBodyRot(bodyRot);
                }
                if (npc instanceof ArmorStand stand) {
                    stand.setHeadPose(headPose);
                }
            });
        }

        // Undo actions run in reverse order once the chat ended, so a spot changed twice ends up as it was first.
        private void onRestore(Runnable action) {
            List<Undo> undos = context.data(RESTORE_KEY, () -> {
                List<Undo> created = new ArrayList<>();
                context.onEnd(() -> {
                    for (int i = created.size() - 1; i >= 0; i--) {
                        WorldRestores.schedule(created.get(i).delayTicks(), created.get(i).action());
                    }
                });
                return created;
            });
            undos.add(new Undo(restoreDelay, action));
        }
    }
}
