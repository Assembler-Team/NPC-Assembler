package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

// A block with an Entity choice (The NPC / The player / Custom UUID) that can be turned external as a whole
// (DataCondition.ENTITY_SETTING, a Text hole taking the entity's UUID).
@ApiStatus.Internal
public interface TargetHolder {
    DataCondition.Target target();

    void setTarget(DataCondition.Target target);

    // the entity's UUID when target is UUID
    String uuid();

    void setUuid(String uuid);

    // What the Entity hole starts with when the choice is turned external: NPC UUID, Player UUID, or a Text block
    // holding the custom UUID.
    static ValueBlock<String> externalBlock(TargetHolder holder) {
        return switch (holder.target()) {
            case NPC -> EntityUuidValue.npc(null);
            case PLAYER -> EntityUuidValue.player(null);
            case UUID -> new TextValue(null, holder.uuid());
        };
    }

    // The choice the Entity hole's value block stands for when it is turned back: NPC UUID / Player UUID set the
    // choice, a value known without running (a Text block) becomes the custom UUID. False when it tells nothing.
    static boolean takeBack(TargetHolder holder, @Nullable ValueBlock<?> value) {
        if (value instanceof EntityUuidValue entity) {
            holder.setTarget(entity.player ? DataCondition.Target.PLAYER : DataCondition.Target.NPC);
            return true;
        }
        if (value != null && value.preview() instanceof String text) {
            holder.setTarget(DataCondition.Target.UUID);
            holder.setUuid(text);
            return true;
        }
        return false;
    }

    // ownValue / setOwnValue of the Entity setting: the custom UUID
    static @Nullable Object ownValue(TargetHolder holder, ExternalSetting<?> setting) {
        return setting == DataCondition.ENTITY_SETTING ? holder.uuid() : null;
    }

    static void setOwnValue(TargetHolder holder, ExternalSetting<?> setting, Object value) {
        if (setting == DataCondition.ENTITY_SETTING && value instanceof String text) {
            holder.setTarget(DataCondition.Target.UUID);
            holder.setUuid(text);
        }
    }
}
