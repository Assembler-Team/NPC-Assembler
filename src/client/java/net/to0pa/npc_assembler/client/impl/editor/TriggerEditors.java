package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.ChatTrigger;
import net.to0pa.npc_assembler.impl.block.TriggerBlock;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

// The trigger settings, shared by the NPC block's page and the Trigger block's panel.
@ApiStatus.Internal
final class TriggerEditors {
    private TriggerEditors() {}

    static void register() {
        BlockEditors.register(BlockKinds.TRIGGER, new BlockEditor<TriggerBlock>() {
            @Override
            public String summary(TriggerBlock block, @Nullable NpcProgram program) {
                return TriggerEditors.summary(block.trigger);
            }

            @Override
            public void buildPanel(BlockPanel panel, TriggerBlock block) {
                build(panel, panel.program(), block.trigger);
                panel.label(Component.translatable("npc_assembler.editor.trigger_block_hint"));
            }
        });
    }

    static String summary(ChatTrigger trigger) {
        if (trigger.type == ChatTrigger.Type.PROXIMITY) {
            return Component.translatable(trigger.onLeave ? "npc_assembler.trigger.summary_leave" : "npc_assembler.trigger.summary_enter",
                    distance(trigger.distance)).getString();
        }
        return Component.translatable(trigger.type.translationKey()).getString();
    }

    private static String distance(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    /**
     * The triggers the NPC does not have yet, not counting {@code except} (the one being changed).
     */
    static List<ChatTrigger> unused(NpcProgram program, @Nullable ChatTrigger except) {
        List<ChatTrigger> used = new ArrayList<>();
        used.add(program.info.trigger);
        for (NpcProgram.LooseStack stack : program.loose) {
            if (!stack.blocks.isEmpty() && stack.blocks.get(0) instanceof TriggerBlock block) {
                used.add(block.trigger);
            }
        }
        List<ChatTrigger> unused = new ArrayList<>();
        for (ChatTrigger.Type type : ChatTrigger.Type.values()) {
            unused.add(new ChatTrigger(type, ChatTrigger.DEFAULT_DISTANCE, false));
            if (type == ChatTrigger.Type.PROXIMITY) {
                unused.add(new ChatTrigger(type, ChatTrigger.DEFAULT_DISTANCE, true));
            }
        }
        unused.removeIf(candidate -> used.stream().anyMatch(trigger -> trigger != except && trigger.sameAs(candidate)));
        return unused;
    }

    /**
     * Changes a trigger about to be added when the NPC already has the same one. False when it has them all.
     */
    static boolean makeUnique(NpcProgram program, ChatTrigger trigger) {
        List<ChatTrigger> unused = unused(program, trigger);
        if (unused.isEmpty()) {
            return false;
        }
        if (unused.stream().noneMatch(trigger::sameAs)) {
            // the other proximity trigger if that one is free, else the first free one
            ChatTrigger free = unused.stream().filter(candidate -> candidate.type == trigger.type).findFirst().orElse(unused.get(0));
            trigger.type = free.type;
            trigger.onLeave = free.onLeave;
        }
        return true;
    }

    // the dropdown, and for proximity the distance and whether it fires on entering or leaving. Only what the NPC's
    // other triggers do not use yet can be picked.
    static void build(BlockPanel panel, NpcProgram program, ChatTrigger trigger) {
        List<ChatTrigger> unused = unused(program, trigger);
        List<ChatTrigger.Type> types = Stream.of(ChatTrigger.Type.values())
                .filter(type -> type == trigger.type || unused.stream().anyMatch(free -> free.type == type)).toList();
        panel.choice("npc_assembler.editor.trigger", types, trigger.type,
                type -> Component.translatable(type.translationKey()), type -> {
                    trigger.type = type;
                    makeUnique(program, trigger); // Proximity: the player entering may be used, but not leaving
                });
        if (trigger.type == ChatTrigger.Type.PROXIMITY) {
            panel.numberField("npc_assembler.editor.trigger_distance", trigger.distance,
                    value -> trigger.distance = ChatTrigger.clampDistance(value));
            List<Boolean> moments = Stream.of(false, true).filter(leave -> leave == trigger.onLeave
                    || unused.stream().anyMatch(free -> free.type == ChatTrigger.Type.PROXIMITY && free.onLeave == leave)).toList();
            panel.choice("npc_assembler.editor.trigger_when", moments, trigger.onLeave,
                    leave -> Component.translatable(leave ? "npc_assembler.editor.trigger_when.leave" : "npc_assembler.editor.trigger_when.enter"),
                    leave -> trigger.onLeave = leave);
        }
    }
}
