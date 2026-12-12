package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.ValueCodecs;
import org.jetbrains.annotations.ApiStatus;

import java.util.Locale;

// How often a block can be used on one NPC, per player or for all together. Counters are saved with the NPC.
@ApiStatus.Internal
public final class UseLimit {
    public static final int MAX = 99999;

    public enum Scope implements StringRepresentable {
        PER_PLAYER, ALL_PLAYERS;

        public static final Codec<Scope> CODEC = StringRepresentable.fromEnum(Scope::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.limit_scope." + getSerializedName();
        }
    }

    public int max;
    public Scope scope;

    public UseLimit(int max, Scope scope) {
        this.max = clamp(max);
        this.scope = scope;
    }

    public static int clamp(int max) {
        return Mth.clamp(max, 0, MAX);
    }

    public static final Codec<UseLimit> CODEC = ValueCodecs.bridged(UseLimit::write, UseLimit::read);

    public void write(ValueOutput output) {
        // 0 (no limit) is the default and is left out
        if (max > 0) {
            output.putInt("limit", max);
        }
        if (scope != Scope.PER_PLAYER) {
            output.store("limit_scope", Scope.CODEC, scope);
        }
    }

    public static UseLimit read(ValueInput input, int defaultMax) {
        Scope scope = input.read("limit_scope", Scope.CODEC).orElse(Scope.PER_PLAYER);
        return new UseLimit(input.getInt("limit").orElse(defaultMax), scope);
    }

    private static UseLimit read(ValueInput input) {
        return read(input, 0);
    }

    // This limit with another maximum (e.g. from a Number value block), rounded and clamped.
    public UseLimit withMax(double max) {
        return new UseLimit(Double.isNaN(max) ? 0 : (int) Math.round(Mth.clamp(max, 0, MAX)), scope);
    }

    public UseLimit copy() {
        return new UseLimit(max, scope);
    }
}
