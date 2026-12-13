package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.*;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

@ApiStatus.Internal
public final class BuiltinEditors {
    private static boolean done;

    private BuiltinEditors() {}

    public static synchronized void init() {
        if (done) {
            return;
        }
        done = true;
        BlockEditors.register(BlockKinds.DIALOG, new BlockEditor<Dialog>() {
            @Override
            public String summary(Dialog dialog, NpcProgram program) {
                String text = dialog.displayName();
                return dialog.pages.size() > 1 ? text + " (" + dialog.pages.size() + ")" : text;
            }

            @Override
            public void buildPanel(BlockPanel panel, Dialog block) {
                ((Inspector) panel).buildDialog(block);
            }
        });
        BlockEditors.register(BlockKinds.COMMAND, new BlockEditor<Command>() {
            @Override
            public String summary(Command command, NpcProgram program) {
                String first = command.commands.isEmpty() ? "" : command.commands.get(0);
                return command.commands.size() > 1 ? first + " +" + (command.commands.size() - 1) : first;
            }

            @Override
            public void buildPanel(BlockPanel panel, Command block) {
                ((Inspector) panel).buildCommand(block);
            }
        });
        BlockEditors.register(BlockKinds.TRADE, new BlockEditor<Trade>() {
            @Override
            public String summary(Trade trade, NpcProgram program) {
                int tradeCount = trade.trades.size();
                return Component.translatable(tradeCount == 1 ? "npc_assembler.editor.trade_count_one" : "npc_assembler.editor.trade_count", tradeCount).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, Trade block) {
                ((Inspector) panel).buildTrade(block);
            }
        });
        BlockEditors.register(BlockKinds.PARTICLE, new BlockEditor<Particle>() {
            @Override
            public String summary(Particle particles, NpcProgram program) {
                return particles.amount + " " + shortId(particles.particle);
            }

            @Override
            public void buildPanel(BlockPanel panel, Particle block) {
                ((Inspector) panel).buildParticles(block);
            }
        });
        BlockEditors.register(BlockKinds.SOUND, new BlockEditor<Sound>() {
            @Override
            public String summary(Sound sound, NpcProgram program) {
                return shortId(sound.sound);
            }

            @Override
            public void buildPanel(BlockPanel panel, Sound block) {
                ((Inspector) panel).buildSound(block);
            }
        });
        // Wait and End use only the public panel methods, as an example for addons
        BlockEditors.register(BlockKinds.WAIT, new BlockEditor<Wait>() {
            @Override
            public String summary(Wait wait, NpcProgram program) {
                String key;
                if (wait.unit == Wait.Unit.SECONDS) {
                    key = "npc_assembler.editor.wait_summary_seconds";
                } else {
                    key = "npc_assembler.editor.wait_summary_ticks";
                }
                return Component.translatable(key, wait.amount).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, Wait wait) {
                // time and unit side by side under one title, like their holes on the block
                panel.caption("npc_assembler.editor.wait_time");
                panel.row(2, 3);
                panel.external(Wait.AMOUNT_SETTING.key());
                panel.intField(null, wait.amount, value -> wait.amount = Wait.clampAmount(value));
                panel.external(Wait.UNIT_SETTING.key());
                panel.choice(null, List.of(Wait.Unit.values()), wait.unit,
                        value -> Component.translatable(value.translationKey()), value -> wait.unit = value);
                panel.external(Wait.FOCUS_SETTING.key());
                panel.toggle("npc_assembler.editor.wait_focus", wait.keepFocus, value -> wait.keepFocus = value);
            }
        });
        ValueEditors.register();
        BlockEditors.register(BlockKinds.WALK, new BlockEditor<Walk>() {
            @Override
            public String summary(Walk walk, NpcProgram program) {
                String prefix = program.info.relative ? "~" : "";
                return prefix + walk.x + " " + prefix + walk.y + " " + prefix + walk.z;
            }

            @Override
            public void buildPanel(BlockPanel panel, Walk block) {
                ((Inspector) panel).buildWalk(block);
            }

            @Override
            public void onCreated(Walk walk) {
                var player = Minecraft.getInstance().player;
                if (player != null) {
                    BlockPos here = player.blockPosition();
                    if (Minecraft.getInstance().screen instanceof EditorScreen editor) {
                        here = Inspector.walkPosition(editor.program(), here);
                    }
                    walk.x = here.getX();
                    walk.y = here.getY();
                    walk.z = here.getZ();
                }
            }
        });
        BlockEditors.register(BlockKinds.GOTO, new BlockEditor<Goto>() {
            @Override
            public String summary(Goto jump, NpcProgram program) {
                return BlockPainter.findDialog(program, jump.target)
                        .map(Dialog::displayName)
                        .orElseGet(() -> Component.translatable("npc_assembler.editor.goto_missing").getString());
            }

            @Override
            public boolean warning(Goto jump, NpcProgram program) {
                return BlockPainter.findDialog(program, jump.target).isEmpty();
            }

            @Override
            public void buildPanel(BlockPanel panel, Goto block) {
                ((Inspector) panel).buildGoto(block);
            }
        });
        BlockEditors.register(BlockKinds.ITEM_REQUEST, new BlockEditor<ItemRequest>() {
            @Override
            public String summary(ItemRequest block, NpcProgram program) {
                return block.item.count + " " + shortId(block.item.id);
            }

            @Override
            public void buildPanel(BlockPanel panel, ItemRequest block) {
                panel.category("npc_assembler.editor.category.items");
                // the item and its amount turn external together (an Item hole and a Number hole)
                panel.external(ItemRequest.ITEM_SETTING.key());
                panel.itemField("npc_assembler.editor.request_item", block.item);
                panel.external(ItemRequest.CONSUME_SETTING.key());
                panel.toggle("npc_assembler.editor.request_consume", block.consume, value -> {
                    block.consume = value;
                    panel.rebuild();
                });
                // the question is asked when taking the items, unless a value block decides
                if (block.consume || block.isExternal(ItemRequest.CONSUME_SETTING.key())) {
                    panel.external(ItemRequest.CONFIRM_SETTING.key());
                    panel.displayTextField("npc_assembler.editor.request_confirm", block.confirmText, 200, value -> block.confirmText = value);
                    panel.external(ItemRequest.YES_SETTING.key());
                    panel.displayTextField("npc_assembler.editor.request_yes", block.confirmYes, 60, value -> block.confirmYes = value);
                    panel.external(ItemRequest.NO_SETTING.key());
                    panel.displayTextField("npc_assembler.editor.request_no", block.confirmNo, 60, value -> block.confirmNo = value);
                }
                limitRows(panel, block.limit, ItemRequest.LIMIT_SETTING.key());
            }
        });
        BlockEditors.register(BlockKinds.REWARD, new BlockEditor<Reward>() {
            @Override
            public String summary(Reward block, NpcProgram program) {
                return block.item.count + " " + shortId(block.item.id);
            }

            @Override
            public void buildPanel(BlockPanel panel, Reward block) {
                panel.category("npc_assembler.editor.category.items");
                panel.external(Reward.ITEM_SETTING.key());
                panel.itemField("npc_assembler.editor.reward_item", block.item);
                limitRows(panel, block.limit, Reward.LIMIT_SETTING.key());
            }
        });
        BlockEditors.register(BlockKinds.EDIT_EQUIPMENT, new BlockEditor<EditEquipment>() {
            @Override
            public ResourceLocation texture(BlockKind kind) {
                return NpcAssembler.id("textures/gui/editor/block_equipment.png");
            }

            @Override
            public String summary(EditEquipment block, NpcProgram program) {
                return block.equipment.firstItem()
                        .map(item -> {
                            int others = block.equipment.itemCount() - 1;
                            return others > 0 ? shortId(item.id) + " +" + others : shortId(item.id);
                        })
                        .orElseGet(() -> Component.translatable("npc_assembler.editor.equipment_none").getString());
            }

            @Override
            public void buildPanel(BlockPanel panel, EditEquipment block) {
                panel.button(Component.translatable("npc_assembler.editor.equipment_reset"), () -> {
                    panel.beforeChange();
                    block.equipment.copyFrom(panel.program().info.equipment);
                    panel.changed();
                    panel.rebuild();
                });
                panel.external(EditEquipment.RESTORE_SETTING.key());
                panel.toggle("npc_assembler.editor.equipment_restore", block.restoreAtEnd, value -> block.restoreAtEnd = value);
                panel.category("npc_assembler.editor.category.equipment");
                // like equipmentRows, each slot with its coin (an Item value block can give it)
                panel.label(Component.translatable("npc_assembler.editor.equipment_help"));
                for (EquipmentSlot slot : Equipment.SLOTS) {
                    panel.external(EditEquipment.slotSetting(slot).key());
                    panel.itemField("npc_assembler.editor.equipment." + slot.getName(), block.equipment.get(slot));
                }
            }

            @Override
            public void onCreated(EditEquipment block) {
                // starts as the NPC's defaults, so only the slots to change need editing
                if (Minecraft.getInstance().screen instanceof EditorScreen editor) {
                    block.equipment.copyFrom(editor.program().info.equipment);
                }
            }
        });
        BlockEditors.register(BlockKinds.EDIT_DATA, new BlockEditor<EditData>() {
            @Override
            public ResourceLocation texture(BlockKind kind) {
                return NpcAssembler.id("textures/gui/editor/block_nbt.png");
            }

            @Override
            public String summary(EditData block, NpcProgram program) {
                if (block.mode == EditData.Mode.MERGE) {
                    return block.data;
                }
                String operation = Component.translatable(block.operation.translationKey()).getString();
                if (block.operation.needsValue()) {
                    return operation + " " + block.path + " " + block.data;
                }
                return operation + " " + block.path;
            }

            @Override
            public boolean warning(EditData block, NpcProgram program) {
                return !block.isValid();
            }

            @Override
            public void buildPanel(BlockPanel panel, EditData block) {
                panel.choice("npc_assembler.editor.edit_data_mode", List.of(EditData.Mode.values()), block.mode,
                        value -> Component.translatable(value.translationKey()), value -> {
                            block.mode = value;
                            panel.rebuild();
                        });
                if (block.mode == EditData.Mode.MERGE) {
                    panel.label(Component.translatable("npc_assembler.editor.edit_data_merge_help"));
                    panel.textField("npc_assembler.editor.edit_data_field", block.data, EditData.MAX_LENGTH, value -> block.data = value);
                } else {
                    panel.label(Component.translatable("npc_assembler.editor.edit_data_modify_help"));
                    panel.textField("npc_assembler.editor.edit_data_path", block.path, EditData.MAX_PATH_LENGTH, value -> block.path = value);
                    panel.choice("npc_assembler.editor.edit_data_operation", List.of(EditData.Operation.values()), block.operation,
                            value -> Component.translatable(value.translationKey()), value -> {
                                block.operation = value;
                                panel.rebuild();
                            });
                    if (block.operation == EditData.Operation.INSERT) {
                        panel.intField("npc_assembler.editor.edit_data_index", block.index, value -> block.index = value);
                    }
                    if (block.operation.needsValue()) {
                        panel.textField("npc_assembler.editor.edit_data_value", block.data, EditData.MAX_LENGTH, value -> block.data = value);
                    }
                }
                if (!block.isValid()) {
                    String key;
                    if (block.mode == EditData.Mode.MERGE) {
                        key = "npc_assembler.editor.edit_data_invalid";
                    } else {
                        key = "npc_assembler.editor.edit_data_invalid_modify";
                    }
                    panel.warning(Component.translatable(key));
                }
            }
        });
        // "Edit score": skin block_scoreboard_modify.png (To0pa's), the default texture path
        BlockEditors.register(BlockKinds.SCOREBOARD_MODIFY, new BlockEditor<ScoreboardModify>() {
            @Override
            public String summary(ScoreboardModify block, NpcProgram program) {
                String who = Component.translatable(block.target == DataCondition.Target.PLAYER
                        ? "npc_assembler.editor.entity_position_player" : "npc_assembler.editor.entity_position_npc").getString();
                String objective = block.isExternal(ScoreboardModify.OBJECTIVE_SETTING.key()) ? "?" : block.objective;
                String amount = block.isExternal(ScoreboardModify.AMOUNT_SETTING.key()) ? "?" : String.valueOf(block.amount);
                return Component.translatable("npc_assembler.editor.scoreboard_summary." + block.operation.getSerializedName(),
                        amount, who, objective).getString();
            }

            @Override
            public boolean warning(ScoreboardModify block, NpcProgram program) {
                return !block.isValid();
            }

            @Override
            public void buildPanel(BlockPanel panel, ScoreboardModify block) {
                panel.label(Component.translatable("npc_assembler.editor.scoreboard_modify_help"));
                panel.choice("npc_assembler.editor.data_condition_target", List.of(DataCondition.Target.values()), block.target,
                        value -> Component.translatable(value.translationKey()), value -> block.target = value);
                panel.external(ScoreboardModify.OBJECTIVE_SETTING.key());
                panel.textField("npc_assembler.editor.scoreboard_objective", block.objective, Scoreboards.MAX_OBJECTIVE_LENGTH,
                        value -> block.objective = value);
                panel.choice("npc_assembler.editor.scoreboard_operation", List.of(ScoreboardModify.Operation.values()), block.operation,
                        value -> Component.translatable(value.translationKey()), value -> {
                            block.operation = value;
                            panel.rebuild();
                        });
                if (block.operation.needsAmount()) {
                    panel.external(ScoreboardModify.AMOUNT_SETTING.key());
                    panel.intField("npc_assembler.editor.scoreboard_amount", block.amount, value -> block.amount = value);
                }
                if (!block.isValid()) {
                    panel.warning(Component.translatable("npc_assembler.editor.scoreboard_invalid"));
                }
            }
        });
        // skin: block_data_condition.png and its C-shape pieces (the default texture path)
        BlockEditors.register(BlockKinds.DATA_CONDITION, new BlockEditor<DataCondition>() {
            @Override
            public String summary(DataCondition block, NpcProgram program) {
                String check = Component.translatable(block.check.translationKey()).getString();
                return block.check.needsValue() ? block.path + " " + check + " " + block.value : block.path + " " + check;
            }

            @Override
            public boolean warning(DataCondition block, NpcProgram program) {
                return !block.isValid();
            }

            @Override
            public void buildPanel(BlockPanel panel, DataCondition block) {
                panel.label(Component.translatable("npc_assembler.editor.data_condition_help"));
                panel.choice("npc_assembler.editor.data_condition_target", List.of(DataCondition.Target.values()), block.target,
                        value -> Component.translatable(value.translationKey()), value -> block.target = value);
                panel.textField("npc_assembler.editor.edit_data_path", block.path, EditData.MAX_PATH_LENGTH, value -> block.path = value);
                panel.choice("npc_assembler.editor.data_condition_check", List.of(DataCondition.Check.values()), block.check,
                        value -> Component.translatable(value.translationKey()), value -> {
                            block.check = value;
                            panel.rebuild();
                        });
                if (block.check.needsValue()) {
                    panel.textField("npc_assembler.editor.edit_data_value", block.value, EditData.MAX_LENGTH, value -> block.value = value);
                }
                if (!block.isValid()) {
                    panel.warning(Component.translatable("npc_assembler.editor.data_condition_invalid"));
                }
            }
        });
        // skin: block_if_condition.png and its C-shape pieces (placeholder: the Random output pieces in Logic's blue)
        BlockEditors.register(BlockKinds.IF_CONDITION, new BlockEditor<IfCondition>() {
            @Override
            public String summary(IfCondition block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, IfCondition block) {
                ((Inspector) panel).buildIf(block);
            }
        });
        // skin: block_random_output.png and its C-shape pieces (the default texture path)
        BlockEditors.register(BlockKinds.RANDOM_OUTPUT, new BlockEditor<RandomOutput>() {
            @Override
            public String summary(RandomOutput block, NpcProgram program) {
                return Component.translatable("npc_assembler.editor.random_output_summary", block.branchCount()).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, RandomOutput block) {
                ((Inspector) panel).buildRandomOutput(block);
            }
        });
        BlockEditors.register(BlockKinds.WORLD_INTERACTION, new BlockEditor<WorldInteraction>() {
            @Override
            public String summary(WorldInteraction block, NpcProgram program) {
                return Component.translatable(block.click.translationKey()).getString() + " " + position(block, program);
            }

            @Override
            public void buildPanel(BlockPanel panel, WorldInteraction block) {
                ((Inspector) panel).buildWorldPosition(block);
                panel.category("npc_assembler.editor.category.options");
                panel.choice("npc_assembler.editor.world_click", List.of(WorldInteraction.Click.values()), block.click,
                        value -> Component.translatable(value.translationKey()), value -> block.click = value);
                worldRows(panel, block);
            }

            @Override
            public void onCreated(WorldInteraction block) {
                aimAtLookedAtBlock(block);
            }
        });
        BlockEditors.register(BlockKinds.PLACE_BLOCK, new BlockEditor<PlaceBlock>() {
            @Override
            public String summary(PlaceBlock block, NpcProgram program) {
                String what = block.useHeldItem ? Component.translatable("npc_assembler.editor.place_held_summary").getString() : shortId(block.block.id);
                return what + " " + position(block, program);
            }

            @Override
            public boolean warning(PlaceBlock block, NpcProgram program) {
                return !block.isValid();
            }

            @Override
            public void buildPanel(BlockPanel panel, PlaceBlock block) {
                ((Inspector) panel).buildWorldPosition(block);
                panel.category("npc_assembler.editor.category.options");
                panel.external(PlaceBlock.HELD_SETTING.key());
                panel.toggle("npc_assembler.editor.place_use_held", block.useHeldItem, value -> {
                    block.useHeldItem = value;
                    panel.rebuild();
                });
                if (!block.useHeldItem || block.isExternal(PlaceBlock.HELD_SETTING.key())) {
                    // a Block value block can fill it (also blocks without an item, like water)
                    panel.external(PlaceBlock.BLOCK_SETTING.key());
                    panel.itemField("npc_assembler.editor.place_block_item", block.block);
                    if (!block.isValid()) {
                        panel.warning(Component.translatable("npc_assembler.editor.place_not_block"));
                    }
                }
                panel.external(PlaceBlock.REPLACE_SETTING.key());
                panel.toggle("npc_assembler.editor.place_replace", block.replace, value -> block.replace = value);
                worldRows(panel, block);
            }

            @Override
            public void onCreated(PlaceBlock block) {
                aimAtLookedAtBlock(block);
            }
        });
        BlockEditors.register(BlockKinds.DESTROY_BLOCK, new BlockEditor<DestroyBlock>() {
            @Override
            public String summary(DestroyBlock block, NpcProgram program) {
                return position(block, program);
            }

            @Override
            public void buildPanel(BlockPanel panel, DestroyBlock block) {
                ((Inspector) panel).buildWorldPosition(block);
                panel.category("npc_assembler.editor.category.options");
                panel.choice("npc_assembler.editor.destroy_speed", List.of(DestroyBlock.Speed.values()), block.speed,
                        value -> Component.translatable(value.translationKey()), value -> block.speed = value);
                panel.external(DestroyBlock.DROPS_SETTING.key());
                panel.toggle("npc_assembler.editor.destroy_drops", block.drops, value -> block.drops = value);
                worldRows(panel, block);
            }

            @Override
            public void onCreated(DestroyBlock block) {
                aimAtLookedAtBlock(block);
            }
        });
        BlockEditors.register(BlockKinds.END, new BlockEditor<End>() {
            @Override
            public void buildPanel(BlockPanel panel, End block) {
                panel.label(Component.translatable("npc_assembler.editor.end_help"));
            }
        });
    }

    public static final BlockEditor<Unknown> UNKNOWN = new BlockEditor<>() {
        @Override
        public String summary(Unknown block, NpcProgram program) {
            return block.type();
        }

        @Override
        public boolean warning(Unknown block, NpcProgram program) {
            return true;
        }

        @Override
        public void buildPanel(BlockPanel panel, Unknown block) {
            panel.warning(Component.translatable("npc_assembler.editor.unknown_help", block.type()));
        }
    };

    // The options every World block shares: look and swing, and reverting the changes after the chat.
    static void worldRows(BlockPanel panel, WorldBlock block) {
        panel.external(WorldBlock.LOOK_SETTING.key());
        panel.toggle("npc_assembler.editor.world_look_swing", block.lookAndSwing, value -> block.lookAndSwing = value);
        panel.external(WorldBlock.RESTORE_SETTING.key());
        panel.toggle("npc_assembler.editor.world_restore", block.restore, value -> {
            block.restore = value;
            panel.rebuild();
        });
        if (block.restore || block.isExternal(WorldBlock.RESTORE_SETTING.key())) {
            // delay and unit side by side with one coin, like their holes on the block (and like Wait)
            panel.caption("npc_assembler.editor.world_restore_delay");
            panel.row(2, 3);
            panel.external(WorldBlock.DELAY_SETTING.key());
            panel.intField(null, block.restoreDelay, value -> block.restoreDelay = Wait.clampAmount(value));
            panel.external(WorldBlock.UNIT_SETTING.key());
            panel.choice(null, List.of(Wait.Unit.values()), block.restoreUnit,
                    value -> Component.translatable(value.translationKey()), value -> block.restoreUnit = value);
        }
    }

    private static String position(WorldBlock block, NpcProgram program) {
        String prefix = program.info.relative ? "~" : "";
        return prefix + block.x + " " + prefix + block.y + " " + prefix + block.z;
    }

    private static void aimAtLookedAtBlock(WorldBlock block) {
        if (Minecraft.getInstance().screen instanceof EditorScreen editor) {
            Inspector.setToLookedAtBlock(editor.program(), block);
        }
    }

    static void limitRows(BlockPanel panel, UseLimit limit, String limitKey) {
        panel.category("npc_assembler.editor.category.limit");
        panel.external(limitKey);
        panel.intField("npc_assembler.editor.limit_max", limit.max, value -> limit.max = UseLimit.clamp(value));
        panel.choice("npc_assembler.editor.limit_scope", List.of(UseLimit.Scope.values()), limit.scope,
                value -> Component.translatable(value.translationKey()), value -> limit.scope = value);
    }

    static void equipmentRows(BlockPanel panel, Equipment equipment) {
        panel.label(Component.translatable("npc_assembler.editor.equipment_help"));
        for (EquipmentSlot slot : Equipment.SLOTS) {
            panel.itemField("npc_assembler.editor.equipment." + slot.getName(), equipment.get(slot));
        }
    }

    private static String shortId(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }
}
