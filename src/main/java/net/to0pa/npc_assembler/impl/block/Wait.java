package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;

@ApiStatus.Internal
public final class Wait extends Program {
    public static final int MAX_AMOUNT = 72000;

    public enum Unit implements StringRepresentable {
        SECONDS(20), TICKS(1);

        public static final Codec<Unit> CODEC = StringRepresentable.fromEnum(Unit::values);

        public final int ticks;

        Unit(int ticks) {
            this.ticks = ticks;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        // "seconds" or "ticks" (any case) as typed in a Text block; anything else is seconds
        public static Unit fromText(String text) {
            return text != null && text.trim().equalsIgnoreCase("ticks") ? TICKS : SECONDS;
        }

        public String translationKey() {
            return "npc_assembler.editor.wait_unit." + getSerializedName();
        }
    }

    public static final ExternalSetting<Double> AMOUNT_SETTING =
            new ExternalSetting<>("amount", "npc_assembler.editor.wait_time", ValueType.NUMBER, "time");
    // on the same line as the time: "Wait time [time] [unit]"
    public static final ExternalSetting<String> UNIT_SETTING =
            new ExternalSetting<>("unit", "npc_assembler.editor.wait_unit", ValueType.TEXT, "time");
    public static final ExternalSetting<Boolean> FOCUS_SETTING =
            new ExternalSetting<>("keep_focus", "npc_assembler.editor.wait_focus", ValueType.BOOLEAN);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(AMOUNT_SETTING, UNIT_SETTING, FOCUS_SETTING);

    public int amount;
    public Unit unit;
    public boolean keepFocus;

    public Wait(String id, int amount, Unit unit, boolean keepFocus) {
        super(id);
        this.amount = clampAmount(amount);
        this.unit = unit;
        this.keepFocus = keepFocus;
    }

    public static int clampAmount(int amount) {
        return Mth.clamp(amount, 0, MAX_AMOUNT);
    }

    // A time from a Number value block: rounded to a whole amount.
    public static int clampAmount(double amount) {
        return Double.isNaN(amount) ? 0 : (int) Math.round(Mth.clamp(amount, 0, MAX_AMOUNT));
    }

    public int ticks() {
        return amount * unit.ticks;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == AMOUNT_SETTING) {
            return (double) amount;
        }
        if (setting == UNIT_SETTING) {
            return unit.getSerializedName();
        }
        return setting == FOCUS_SETTING ? keepFocus : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == AMOUNT_SETTING && value instanceof Double number) {
            amount = clampAmount(number);
        } else if (setting == UNIT_SETTING && value instanceof String newUnit) {
            unit = Unit.fromText(newUnit);
        } else if (setting == FOCUS_SETTING && value instanceof Boolean focus) {
            keepFocus = focus;
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.WAIT;
    }

    @Override
    protected void write(ValueOutput output) {
        if (amount > 0) {
            output.putInt("amount", amount);
        }
        if (unit != Unit.SECONDS) {
            output.store("unit", Unit.CODEC, unit);
        }
        if (keepFocus) {
            output.putBoolean("keep_focus", keepFocus);
        }
    }

    static Wait read(String id, ValueInput input) {
        Unit unit = input.read("unit", Unit.CODEC).orElse(Unit.SECONDS);
        return new Wait(id, input.getIntOr("amount", 0), unit, input.getBooleanOr("keep_focus", false));
    }

    @Override
    public Wait copy() {
        return copyExternals(new Wait(id, amount, unit, keepFocus));
    }

    public static Wait createDefault() {
        return new Wait(null, 3, Unit.SECONDS, true);
    }

}
