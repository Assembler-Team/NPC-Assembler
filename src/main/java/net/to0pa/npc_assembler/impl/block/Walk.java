package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.server.NpcWalks;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

@ApiStatus.Internal
public final class Walk extends Program {
    public int x;
    public int y;
    public int z;
    public boolean followPlayer;
    public boolean waitArrival;
    public double speed = 1.0;
    public boolean returnAfter;
    public boolean teleport;

    public static final double MIN_SPEED = 0.1;
    public static final double MAX_SPEED = 5.0;

    // x, y and z share the "Position" line
    public static final ExternalSetting<Double> X_SETTING =
            ExternalSetting.coordinate("x", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.X);
    public static final ExternalSetting<Double> Y_SETTING =
            ExternalSetting.coordinate("y", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Y);
    public static final ExternalSetting<Double> Z_SETTING =
            ExternalSetting.coordinate("z", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Z);
    public static final ExternalSetting<Boolean> TELEPORT_SETTING =
            new ExternalSetting<>("teleport", "npc_assembler.editor.line.walk_teleport", ValueType.BOOLEAN);
    public static final ExternalSetting<Double> SPEED_SETTING =
            new ExternalSetting<>("speed", "npc_assembler.editor.line.walk_speed", ValueType.NUMBER);
    public static final ExternalSetting<Boolean> FOLLOW_SETTING =
            new ExternalSetting<>("follow_player", "npc_assembler.editor.line.walk_follow", ValueType.BOOLEAN);
    public static final ExternalSetting<Boolean> WAIT_SETTING =
            new ExternalSetting<>("wait_arrival", "npc_assembler.editor.line.walk_wait", ValueType.BOOLEAN);
    public static final ExternalSetting<Boolean> RETURN_SETTING =
            new ExternalSetting<>("return_after", "npc_assembler.editor.line.walk_return", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(X_SETTING, Y_SETTING, Z_SETTING,
            TELEPORT_SETTING, SPEED_SETTING, FOLLOW_SETTING, WAIT_SETTING, RETURN_SETTING);

    public Walk(String id, int x, int y, int z, boolean followPlayer, boolean waitArrival) {
        super(id);
        this.x = x;
        this.y = y;
        this.z = z;
        this.followPlayer = followPlayer;
        this.waitArrival = waitArrival;
    }

    public static Walk createDefault() {
        return new Walk(null, 0, 64, 0, false, true);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == X_SETTING) {
            return (double) x;
        } else if (setting == Y_SETTING) {
            return (double) y;
        } else if (setting == Z_SETTING) {
            return (double) z;
        } else if (setting == TELEPORT_SETTING) {
            return teleport;
        } else if (setting == SPEED_SETTING) {
            return speed;
        } else if (setting == FOLLOW_SETTING) {
            return followPlayer;
        } else if (setting == WAIT_SETTING) {
            return waitArrival;
        } else if (setting == RETURN_SETTING) {
            return returnAfter;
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
            } else if (setting == SPEED_SETTING) {
                speed = clampSpeed(number);
            }
        } else if (value instanceof Boolean on) {
            if (setting == TELEPORT_SETTING) {
                teleport = on;
            } else if (setting == FOLLOW_SETTING) {
                followPlayer = on;
            } else if (setting == WAIT_SETTING) {
                waitArrival = on;
            } else if (setting == RETURN_SETTING) {
                returnAfter = on;
            }
        }
    }

    private static int toCoordinate(double number) {
        return (int) Math.round(Mth.clamp(number, -30_000_000, 30_000_000));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.WALK;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("pos", BlockPos.CODEC, new BlockPos(x, y, z));
        if (followPlayer) {
            output.putBoolean("follow_player", true);
        }
        if (waitArrival) {
            output.putBoolean("wait_arrival", true);
        }
        if (speed != 1.0) {
            output.putDouble("speed", speed);
        }
        if (returnAfter) {
            output.putBoolean("return_after", true);
        }
        if (teleport) {
            output.putBoolean("teleport", true);
        }
    }

    public static double clampSpeed(double speed) {
        return Double.isNaN(speed) ? 1.0 : Mth.clamp(speed, MIN_SPEED, MAX_SPEED);
    }

    static Walk read(String id, ValueInput input) {
        BlockPos pos = input.read("pos", BlockPos.CODEC).orElse(BlockPos.ZERO);
        Walk block = new Walk(id, pos.getX(), pos.getY(), pos.getZ(),
                input.getBooleanOr("follow_player", false), input.getBooleanOr("wait_arrival", false));
        block.speed = clampSpeed(input.getDoubleOr("speed", 1.0));
        block.returnAfter = input.getBooleanOr("return_after", false);
        block.teleport = input.getBooleanOr("teleport", false);
        return block;
    }

    @Override
    public Walk copy() {
        Walk copy = new Walk(id, x, y, z, followPlayer, waitArrival);
        copy.speed = speed;
        copy.returnAfter = returnAfter;
        copy.teleport = teleport;
        return copyExternals(copy);
    }

    private static final class WalkBack {
        BlockPos start;
        BlockPos origin;
        double speed = 1.0;
        boolean teleport;
    }

    /**
     * Where and how to walk. The position is as a program gives it.
     */
    public record Order(double x, double y, double z, double speed, boolean followPlayer, boolean teleport,
                        boolean waitArrival, boolean returnAfter) {}

    /**
     * Sends the NPC to a position (relative to its home when the program uses relative positions). Does nothing
     * without an NPC.
     *
     * @return tells when it arrived, empty when there is nothing to wait for
     */
    public static Optional<BooleanSupplier> walk(BlockContext context, Order order) {
        Entity npc = context.npc();
        if (npc == null) {
            return Optional.empty(); // testing without an NPC
        }
        WalkBack back = context.data("npc_assembler:walk_back", () -> {
            WalkBack created = new WalkBack();
            context.onEnd(() -> {
                if (created.origin != null && !npc.isRemoved()) {
                    if (created.teleport) {
                        NpcWalks.teleport(npc, created.origin, null);
                    } else {
                        NpcWalks.start(npc, created.origin, null, created.speed);
                    }
                }
            });
            return created;
        });
        double speed = clampSpeed(order.speed());
        if (back.start == null) {
            back.start = npc.blockPosition();
        }
        if (order.returnAfter()) {
            back.origin = back.start;
            back.speed = speed;
            back.teleport = order.teleport();
        }
        BlockPos target = context.program().info.resolve(toCoordinate(order.x()), toCoordinate(order.y()),
                toCoordinate(order.z()), back.start);
        ServerPlayer followed = order.followPlayer() ? context.player() : null;
        if (order.teleport()) {
            NpcWalks.teleport(npc, target, followed);
            return Optional.empty();
        }
        NpcWalks.start(npc, target, followed, speed);
        return order.waitArrival() ? Optional.of(() -> !NpcWalks.isWalking(npc)) : Optional.empty();
    }

}
