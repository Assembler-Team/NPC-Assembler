package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.Consumer;

// The "Entity" choice of the blocks that read or change an entity (Entity data, Entity position, Get score, Edit
// score, the legacy Check entity data): The NPC / The player / Custom UUID (then a UUID field follows). Its coin
// turns the whole choice external: a Text hole that NPC UUID / Player UUID (or any Text value giving a UUID) fill.
@ApiStatus.Internal
final class TargetChoice {
    private TargetChoice() {}

    // the short name of the entity in summaries: NPC / Player / UUID
    static String whoKey(DataCondition.Target target) {
        return switch (target) {
            case NPC -> "npc_assembler.editor.entity_position_npc";
            case PLAYER -> "npc_assembler.editor.entity_position_player";
            case UUID -> "npc_assembler.editor.entity_position_uuid";
        };
    }

    static void build(BlockPanel panel, Program block, DataCondition.Target target, Consumer<DataCondition.Target> setTarget,
                      String uuid, Consumer<String> setUuid) {
        // the coin turns the whole choice external: a Text hole taking the entity's UUID (NPC UUID, Player UUID...)
        // a narrator has no NPC: The NPC is not offered (a block still aimed at it is switched to the player)
        List<DataCondition.Target> targets = List.of(DataCondition.Target.values());
        if (panel.narrator()) {
            targets = targets.stream().filter(value -> value != DataCondition.Target.NPC).toList();
            if (target == DataCondition.Target.NPC) {
                panel.beforeChange();
                target = DataCondition.Target.PLAYER;
                setTarget.accept(target);
                panel.changed();
            }
        }
        panel.external(DataCondition.ENTITY_SETTING.key());
        panel.choice("npc_assembler.editor.data_condition_target", targets, target,
                value -> Component.translatable(value.translationKey()), value -> {
                    setTarget.accept(value);
                    panel.rebuild();
                });
        if (target == DataCondition.Target.UUID && block.input(DataCondition.ENTITY_SETTING.key()) == null) {
            panel.textField("npc_assembler.editor.target_uuid", uuid, DataCondition.MAX_UUID_LENGTH, setUuid);
        }
    }
}
