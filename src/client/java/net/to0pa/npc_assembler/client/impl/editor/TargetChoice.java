package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import net.to0pa.npc_assembler.impl.block.TargetHolder;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// The "Entity" choice of blocks that read or change an entity (Entity data, Entity position, Get score, Edit score):
// The NPC / The player / Custom UUID (followed by a UUID field). Its coin turns the whole choice external: a Text hole
// that NPC UUID / Player UUID (or any Text value giving a UUID) fill.
@ApiStatus.Internal
final class TargetChoice {
    private static final List<DataCondition.Target> ALL_TARGETS = List.of(DataCondition.Target.values());
    private static final List<DataCondition.Target> NARRATOR_TARGETS = List.of(DataCondition.Target.PLAYER, DataCondition.Target.UUID);

    private TargetChoice() {}

    static <T extends Program & TargetHolder> void build(BlockPanel panel, T block) {
        // A narrator has no NPC: omit The NPC from the choices without mutating block state during panel layout.
        List<DataCondition.Target> targets = panel.narrator() ? NARRATOR_TARGETS : ALL_TARGETS;
        DataCondition.Target target = block.target();
        panel.external(DataCondition.ENTITY_SETTING.key());
        panel.choice("npc_assembler.editor.data_condition_target", targets, target,
                value -> Component.translatable(value.translationKey()), value -> {
                    block.setTarget(value);
                    panel.rebuild();
                });
        if (target == DataCondition.Target.UUID && block.input(DataCondition.ENTITY_SETTING.key()) == null) {
            panel.textField("npc_assembler.editor.target_uuid", block.uuid(), DataCondition.MAX_UUID_LENGTH, block::setUuid);
        }
    }
}
