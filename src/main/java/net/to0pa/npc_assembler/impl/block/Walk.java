package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.api.BlockKind;
import net.to0pa.npc_assembler.api.BlockResult;
import net.to0pa.npc_assembler.api.ExternalSetting;
import net.to0pa.npc_assembler.api.Program;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.server.NpcWalks;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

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

    @Override
    public BlockResult run(BlockContext context) {
        Entity npc = context.npc();
        if (npc == null) {
            return BlockResult.next(); // testing without an NPC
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
        boolean followPlayer = valueOf(FOLLOW_SETTING, this.followPlayer, context);
        boolean teleport = valueOf(TELEPORT_SETTING, this.teleport, context);
        double speed = clampSpeed(valueOf(SPEED_SETTING, this.speed, context));
        int x = toCoordinate(valueOf(X_SETTING, (double) this.x, context));
        int y = toCoordinate(valueOf(Y_SETTING, (double) this.y, context));
        int z = toCoordinate(valueOf(Z_SETTING, (double) this.z, context));
        if (back.start == null) {
            back.start = npc.blockPosition();
        }
        if (valueOf(RETURN_SETTING, returnAfter, context)) {
            back.origin = back.start;
            back.speed = speed;
            back.teleport = teleport;
        }
        BlockPos target = context.program().info.resolve(x, y, z, back.start);
        if (teleport) {
            NpcWalks.teleport(npc, target,
                    followPlayer ? context.player() : null);
            return BlockResult.next();
        }
        NpcWalks.start(npc, target,
                followPlayer ? context.player() : null, speed);
        if (!valueOf(WAIT_SETTING, waitArrival, context)) {
            return BlockResult.next();
        }
        // following: the player has to move, so the dialog pauses. Otherwise only the box is hidden,
        // like a cinematic: the player stays frozen and looking at the NPC (when those are on)
        return BlockResult.waitUntil(() -> !NpcWalks.isWalking(npc), !followPlayer);
    }

}
