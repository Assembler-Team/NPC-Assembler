package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.Locale;
import java.util.Optional;

/**
 * What starts a chat with an NPC: a click on it, or a player coming near it or going away from it. The NPC block has
 * one (right click by default), and every Trigger block on the canvas adds another, which runs its own blocks.
 */
@ApiStatus.Internal
public final class ChatTrigger {
    public static final double MIN_DISTANCE = 0.5;
    // the server looks this far around each player for NPCs
    public static final double MAX_DISTANCE = 32.0;
    public static final double DEFAULT_DISTANCE = 5.0;

    public enum Type implements StringRepresentable {
        RIGHT_CLICK,
        LEFT_CLICK,
        SNEAK_CLICK,
        PROXIMITY;

        public static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.trigger." + getSerializedName();
        }

        static Type byName(String name) {
            for (Type type : values()) {
                if (type.getSerializedName().equals(name)) {
                    return type;
                }
            }
            return RIGHT_CLICK;
        }
    }

    public Type type = Type.RIGHT_CLICK;
    // proximity: how near, in blocks
    public double distance = DEFAULT_DISTANCE;
    // proximity: when the player goes out of the distance instead of when they come into it
    public boolean onLeave;

    public ChatTrigger() {}

    public ChatTrigger(Type type, double distance, boolean onLeave) {
        this.type = type;
        this.distance = clampDistance(distance);
        this.onLeave = onLeave;
    }

    public static double clampDistance(double distance) {
        return Double.isNaN(distance) ? DEFAULT_DISTANCE : Mth.clamp(distance, MIN_DISTANCE, MAX_DISTANCE);
    }

    public boolean isDefault() {
        return type == Type.RIGHT_CLICK && distance == DEFAULT_DISTANCE && !onLeave;
    }

    /**
     * Whether both fire at the same moment, so an NPC can only have one of them. Coming near and going away are two
     * triggers; the distance does not make another one.
     */
    public boolean sameAs(ChatTrigger other) {
        return type == other.type && (type != Type.PROXIMITY || onLeave == other.onLeave);
    }

    public ChatTrigger copy() {
        return new ChatTrigger(type, distance, onLeave);
    }

    public void write(ValueOutput output) {
        if (type != Type.RIGHT_CLICK) {
            output.store("type", Type.CODEC, type);
        }
        if (distance != DEFAULT_DISTANCE) {
            output.putDouble("distance", distance);
        }
        if (onLeave) {
            output.putBoolean("on_leave", true);
        }
    }

    public static ChatTrigger read(ValueInput input) {
        return new ChatTrigger(input.read("type", Type.CODEC).orElse(Type.RIGHT_CLICK),
                input.getDoubleOr("distance", DEFAULT_DISTANCE), input.getBooleanOr("on_leave", false));
    }

    // in the module's trigger list (see CompiledNpc), read by the server only
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", type.getSerializedName());
        tag.putDouble("distance", distance);
        tag.putBoolean("on_leave", onLeave);
        return tag;
    }

    public static Optional<ChatTrigger> fromTag(CompoundTag tag) {
        return Optional.of(new ChatTrigger(Type.byName(NbtAccess.string(tag, "type")),
                NbtAccess.number(tag, "distance", DEFAULT_DISTANCE), NbtAccess.bool(tag, "on_leave")));
    }
}
