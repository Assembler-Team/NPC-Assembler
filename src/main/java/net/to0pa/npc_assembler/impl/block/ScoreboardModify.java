package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;
import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.api.BlockKind;
import net.to0pa.npc_assembler.api.BlockResult;
import net.to0pa.npc_assembler.api.ExternalSetting;
import net.to0pa.npc_assembler.api.Program;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

// "Edit score": changes the NPC's or the player's score in a scoreboard objective, like /scoreboard players
// set / add / remove / reset. Set, add and remove make the objective (dummy) when it doesn't exist yet; objectives
// with a read-only criteria (health, ...) are left alone. The amount and the objective can be external.
@ApiStatus.Internal
public final class ScoreboardModify extends Program {
    public enum Operation implements StringRepresentable {
        SET, ADD, REMOVE, RESET;

        public static final Codec<Operation> CODEC = StringRepresentable.fromEnum(Operation::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.scoreboard_operation." + getSerializedName();
        }

        public boolean needsAmount() {
            return this != RESET;
        }
    }

    public static final ExternalSetting<String> OBJECTIVE_SETTING =
            new ExternalSetting<>("objective", "npc_assembler.editor.scoreboard_objective", ValueType.TEXT);
    public static final ExternalSetting<Double> AMOUNT_SETTING =
            new ExternalSetting<>("amount", "npc_assembler.editor.scoreboard_amount", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(OBJECTIVE_SETTING, AMOUNT_SETTING);

    public DataCondition.Target target;
    public String objective;
    public Operation operation;
    public int amount;

    public ScoreboardModify(String id, DataCondition.Target target, String objective, Operation operation, int amount) {
        super(id);
        this.target = target;
        this.objective = objective;
        this.operation = operation;
        this.amount = amount;
    }

    public static ScoreboardModify createDefault() {
        return new ScoreboardModify(null, DataCondition.Target.PLAYER, "score", Operation.ADD, 1);
    }

    // A score from a Number value block: rounded to a whole number.
    public static int toScore(double value) {
        return Double.isNaN(value) ? 0 : (int) Math.round(Mth.clamp(value, Integer.MIN_VALUE, Integer.MAX_VALUE));
    }

    public boolean isValid() {
        return isExternal(OBJECTIVE_SETTING.key()) || !objective.isBlank();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == OBJECTIVE_SETTING) {
            return objective;
        }
        return setting == AMOUNT_SETTING ? (double) amount : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == OBJECTIVE_SETTING && value instanceof String text) {
            objective = text.length() > Scoreboards.MAX_OBJECTIVE_LENGTH ? text.substring(0, Scoreboards.MAX_OBJECTIVE_LENGTH) : text;
        } else if (setting == AMOUNT_SETTING && value instanceof Double number) {
            amount = toScore(number);
        }
    }

    @Override
    public BlockResult run(BlockContext context) {
        Entity entity = target == DataCondition.Target.PLAYER ? context.player() : context.npc();
        String name = context.fill(valueOf(OBJECTIVE_SETTING, objective, context)).trim();
        if (entity == null || name.isEmpty()) {
            return BlockResult.next();
        }
        Objective found = Scoreboards.writable(context.server(), name, operation != Operation.RESET);
        if (found == null) {
            return BlockResult.next();
        }
        int value = toScore(valueOf(AMOUNT_SETTING, (double) amount, context));
        switch (operation) {
            case SET -> Scoreboards.set(context.server(), entity, found, value);
            case ADD -> Scoreboards.add(context.server(), entity, found, value);
            case REMOVE -> Scoreboards.add(context.server(), entity, found, -value);
            case RESET -> Scoreboards.reset(context.server(), entity, found);
        }
        return BlockResult.next();
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.SCOREBOARD_MODIFY;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("target", DataCondition.Target.CODEC, target);
        output.putString("objective", objective);
        output.store("operation", Operation.CODEC, operation);
        if (operation.needsAmount()) {
            output.putInt("amount", amount);
        }
    }

    static ScoreboardModify read(String id, ValueInput input) {
        return new ScoreboardModify(id,
                input.read("target", DataCondition.Target.CODEC).orElse(DataCondition.Target.PLAYER),
                input.getStringOr("objective", ""),
                input.read("operation", Operation.CODEC).orElse(Operation.ADD),
                input.getIntOr("amount", 0));
    }

    @Override
    public ScoreboardModify copy() {
        return copyExternals(new ScoreboardModify(id, target, objective, operation, amount));
    }
}
