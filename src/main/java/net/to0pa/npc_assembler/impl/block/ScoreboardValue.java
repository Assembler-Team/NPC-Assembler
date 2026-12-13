package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import org.jspecify.annotations.Nullable;
import java.util.List;
import org.jetbrains.annotations.ApiStatus;

// Number value block "Get score": the NPC's or the player's score in a scoreboard objective (like
// /scoreboard players get). The objective name can use ${player} like commands. No objective, or no score in it:
// no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class ScoreboardValue extends InlineValue<Double> implements TargetHolder {
    // the objective can be external (a Text hole), and so can the Entity choice
    public static final ExternalSetting<String> OBJECTIVE_SETTING =
            new ExternalSetting<>("objective", "npc_assembler.editor.scoreboard_objective", ValueType.TEXT);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(OBJECTIVE_SETTING, DataCondition.ENTITY_SETTING);

    public DataCondition.Target target;
    // the entity's UUID when target is UUID
    public String uuid = "";
    public String objective;

    public ScoreboardValue(String id, DataCondition.Target target, String objective) {
        super(id);
        this.target = target;
        this.objective = objective;
    }

    public static ScoreboardValue createDefault() {
        return new ScoreboardValue(null, DataCondition.Target.PLAYER, "score");
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // [objective] of [entity] while either is external (the other one shown as its text), else a plain value block
    @Override
    public List<ExternalSetting<?>> holes() {
        return DataCondition.targetHoles(this, OBJECTIVE_SETTING, SETTINGS);
    }

    @Override
    public @Nullable String inlineText(ExternalSetting<?> setting) {
        return setting == OBJECTIVE_SETTING ? objective : DataCondition.whoName(target);
    }

    @Override
    public Component symbolText() {
        return Component.translatable("npc_assembler.editor.target_of_word");
    }

    @Override
    public DataCondition.Target target() {
        return target;
    }

    @Override
    public void setTarget(DataCondition.Target target) {
        this.target = target;
    }

    @Override
    public String uuid() {
        return uuid;
    }

    @Override
    public void setUuid(String uuid) {
        this.uuid = DataCondition.clampUuid(uuid);
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        return setting == OBJECTIVE_SETTING ? objective : TargetHolder.ownValue(this, setting);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == OBJECTIVE_SETTING && value instanceof String text) {
            objective = text.length() > Scoreboards.MAX_OBJECTIVE_LENGTH ? text.substring(0, Scoreboards.MAX_OBJECTIVE_LENGTH) : text;
        } else {
            TargetHolder.setOwnValue(this, setting, value);
        }
    }

    public boolean isValid() {
        return isExternal(OBJECTIVE_SETTING.key()) || !objective.isBlank();
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.SCOREBOARD_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("target", DataCondition.Target.CODEC, target);
        if (target == DataCondition.Target.UUID && !uuid.isEmpty()) {
            output.putString("uuid", uuid);
        }
        output.putString("objective", objective);
    }

    static ScoreboardValue read(String id, ValueInput input) {
        ScoreboardValue block = new ScoreboardValue(id,
                DataCondition.readTarget(input, DataCondition.Target.PLAYER),
                input.getStringOr("objective", ""));
        block.uuid = DataCondition.readUuid(input);
        return block;
    }

    @Override
    public ScoreboardValue copy() {
        ScoreboardValue copy = copyExternals(new ScoreboardValue(id, target, objective));
        copy.uuid = uuid;
        return copy;
    }
}
