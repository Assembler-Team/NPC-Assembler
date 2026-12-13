package net.to0pa.npc_assembler.impl.block;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSpawnParticles;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;

@ApiStatus.Internal
public final class Particle extends Program {
    public static final int MAX_AMOUNT = 500;
    public static final double MAX_RADIUS = 16;
    public static final double MAX_OFFSET = 32;

    // the offset's x, y and z share the "Offset" line
    public static final ExternalSetting<String> PARTICLE_SETTING =
            new ExternalSetting<>("particle", "npc_assembler.editor.line.particle", ValueType.TEXT);
    public static final ExternalSetting<Double> X_SETTING =
            new ExternalSetting<>("x", "npc_assembler.editor.line.particle_offset", ValueType.NUMBER, "offset");
    public static final ExternalSetting<Double> Y_SETTING =
            new ExternalSetting<>("y", "npc_assembler.editor.line.particle_offset", ValueType.NUMBER, "offset");
    public static final ExternalSetting<Double> Z_SETTING =
            new ExternalSetting<>("z", "npc_assembler.editor.line.particle_offset", ValueType.NUMBER, "offset");
    public static final ExternalSetting<Double> AMOUNT_SETTING =
            new ExternalSetting<>("amount", "npc_assembler.editor.line.particle_amount", ValueType.NUMBER);
    public static final ExternalSetting<Double> RADIUS_SETTING =
            new ExternalSetting<>("radius", "npc_assembler.editor.line.particle_radius", ValueType.NUMBER);
    public static final ExternalSetting<Double> SPEED_SETTING =
            new ExternalSetting<>("speed", "npc_assembler.editor.line.particle_speed", ValueType.NUMBER);
    public static final ExternalSetting<Double> GRAVITY_SETTING =
            new ExternalSetting<>("gravity", "npc_assembler.editor.line.particle_gravity", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(PARTICLE_SETTING, X_SETTING, Y_SETTING,
            Z_SETTING, AMOUNT_SETTING, RADIUS_SETTING, SPEED_SETTING, GRAVITY_SETTING);

    public String particle;
    public double x;
    public double y;
    public double z;
    public int amount;
    public double radius;
    public double speed;
    public double gravity = Double.NaN;

    public Particle(String id, String particle, double x, double y, double z, int amount, double radius, double speed) {
        super(id);
        this.particle = particle;
        this.x = x;
        this.y = y;
        this.z = z;
        this.amount = clampAmount(amount);
        this.radius = clampRadius(radius);
        this.speed = clampSpeed(speed);
    }

    public static Particle createDefault() {
        return new Particle(null, "happy_villager", 0, 2.2, 0, 10, 0.5, 0.02);
    }

    public static int clampAmount(int amount) {
        return Mth.clamp(amount, 1, MAX_AMOUNT);
    }

    public static double clampRadius(double radius) {
        return Double.isNaN(radius) ? 0 : Mth.clamp(radius, 0, MAX_RADIUS);
    }

    public static double clampSpeed(double speed) {
        return Double.isNaN(speed) ? 0 : Mth.clamp(speed, 0, 5);
    }

    public static double clampOffset(double offset) {
        return Double.isNaN(offset) ? 0 : Mth.clamp(offset, -MAX_OFFSET, MAX_OFFSET);
    }

    public boolean hasGravity() {
        return !Double.isNaN(gravity);
    }

    public static double clampGravity(double gravity) {
        return Double.isNaN(gravity) ? Double.NaN : Mth.clamp(gravity, -5, 5);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == PARTICLE_SETTING) {
            return particle;
        } else if (setting == X_SETTING) {
            return x;
        } else if (setting == Y_SETTING) {
            return y;
        } else if (setting == Z_SETTING) {
            return z;
        } else if (setting == AMOUNT_SETTING) {
            return (double) amount;
        } else if (setting == RADIUS_SETTING) {
            return radius;
        } else if (setting == SPEED_SETTING) {
            return speed;
        } else if (setting == GRAVITY_SETTING) {
            return hasGravity() ? gravity : 0.0; // the particle's own gravity has no number: start at 0
        }
        return null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == PARTICLE_SETTING && value instanceof String text) {
            particle = text.trim();
        } else if (value instanceof Double number) {
            if (setting == X_SETTING) {
                x = clampOffset(number);
            } else if (setting == Y_SETTING) {
                y = clampOffset(number);
            } else if (setting == Z_SETTING) {
                z = clampOffset(number);
            } else if (setting == AMOUNT_SETTING) {
                amount = clampAmount(number);
            } else if (setting == RADIUS_SETTING) {
                radius = clampRadius(number);
            } else if (setting == SPEED_SETTING) {
                speed = clampSpeed(number);
            } else if (setting == GRAVITY_SETTING) {
                gravity = clampGravity(number);
            }
        }
    }

    // An amount from a Number value block: rounded.
    public static int clampAmount(double amount) {
        return Double.isNaN(amount) ? 1 : (int) Math.round(Mth.clamp(amount, 1, MAX_AMOUNT));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.PARTICLE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("particle", particle);
        if (x != 0) {
            output.putDouble("x", x);
        }
        if (y != 0) {
            output.putDouble("y", y);
        }
        if (z != 0) {
            output.putDouble("z", z);
        }
        if (amount != 10) {
            output.putInt("amount", amount);
        }
        if (radius != 0) {
            output.putDouble("radius", radius);
        }
        if (speed != 0) {
            output.putDouble("speed", speed);
        }
        if (hasGravity()) {
            output.putDouble("gravity", gravity);
        }
    }

    static Particle read(String id, ValueInput input) {
        Particle block = new Particle(id, input.getStringOr("particle", ""), clampOffset(input.getDoubleOr("x", 0)),
                clampOffset(input.getDoubleOr("y", 0)), clampOffset(input.getDoubleOr("z", 0)),
                input.getIntOr("amount", 10), input.getDoubleOr("radius", 0), input.getDoubleOr("speed", 0));
        double gravity = input.getDoubleOr("gravity", Double.NaN);
        block.gravity = Double.isNaN(gravity) ? Double.NaN : Mth.clamp(gravity, -5, 5);
        return block;
    }

    @Override
    public Particle copy() {
        Particle copy = new Particle(id, particle, x, y, z, amount, radius, speed);
        copy.gravity = gravity;
        return copyExternals(copy);
    }

    /**
     * Shows particles at an offset from the NPC (the player when testing without one). A gravity of NaN leaves the
     * particle's own.
     */
    public static void spawn(BlockContext context, String particle, double x, double y, double z, double amountGiven,
                             double radiusGiven, double speedGiven, double gravityGiven) {
        int amount = clampAmount(amountGiven);
        double radius = clampRadius(radiusGiven);
        double speed = clampSpeed(speedGiven);
        double gravity = clampGravity(gravityGiven);
        boolean hasGravity = !Double.isNaN(gravity);
        Entity source = context.source();
        double px = source.getX() + clampOffset(x);
        double py = source.getY() + clampOffset(y);
        double pz = source.getZ() + clampOffset(z);
        ResourceLocation particleId = particle == null ? null : ResourceLocation.tryParse(particle.trim().toLowerCase(Locale.ROOT));
        if (particleId != null) {
            ClientboundSpawnParticles packet = new ClientboundSpawnParticles(
                    particleId, px, py, pz, amount, (float) radius, (float) speed,
                    hasGravity ? (float) gravity : 0.0F, hasGravity);
            for (ServerPlayer target : context.level().players()) {
                if (target.distanceToSqr(px, py, pz) < 64 * 64) {
                    PacketDistributor.sendToPlayer(target, packet);
                }
            }
        }
    }

}
