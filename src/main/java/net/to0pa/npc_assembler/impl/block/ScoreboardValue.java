package net.to0pa.npc_assembler.impl.block;

import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.api.BlockKind;
import net.to0pa.npc_assembler.api.ValueBlock;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

// Number value block "Get score": the NPC's or the player's score in a scoreboard objective (like
// /scoreboard players get). The objective name can use ${player} like commands. No objective, or no score in it:
// no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class ScoreboardValue extends ValueBlock<Double> {
    public DataCondition.Target target;
    public String objective;

    public ScoreboardValue(String id, DataCondition.Target target, String objective) {
        super(id);
        this.target = target;
        this.objective = objective;
    }

    public static ScoreboardValue createDefault() {
        return new ScoreboardValue(null, DataCondition.Target.PLAYER, "score");
    }

    public boolean isValid() {
        return !objective.isBlank();
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public @Nullable Double value(@Nullable BlockContext context) {
        if (context == null || !isValid()) {
            return null;
        }
        Entity entity = target == DataCondition.Target.PLAYER ? context.player() : context.npc();
        if (entity == null) {
            return null;
        }
        Integer score = Scoreboards.get(context.server(), entity, context.fill(objective).trim());
        return score == null ? null : (double) score;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.SCOREBOARD_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("target", DataCondition.Target.CODEC, target);
        output.putString("objective", objective);
    }

    static ScoreboardValue read(String id, ValueInput input) {
        return new ScoreboardValue(id,
                input.read("target", DataCondition.Target.CODEC).orElse(DataCondition.Target.PLAYER),
                input.getStringOr("objective", ""));
    }

    @Override
    public ScoreboardValue copy() {
        return new ScoreboardValue(id, target, objective);
    }
}
