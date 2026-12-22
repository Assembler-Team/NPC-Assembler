package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.BlockValue;
import net.to0pa.npc_assembler.impl.block.IsEmptyValue;
import net.to0pa.npc_assembler.impl.block.LogicGateValue;
import net.to0pa.npc_assembler.impl.block.ItemValue;
import net.to0pa.npc_assembler.impl.block.MergeTextValue;
import net.to0pa.npc_assembler.impl.block.NumberValue;
import net.to0pa.npc_assembler.impl.block.BooleanValue;
import net.to0pa.npc_assembler.impl.block.CalculationValue;
import net.to0pa.npc_assembler.impl.block.CompareValue;
import net.to0pa.npc_assembler.impl.block.CompareSlotValue;
import net.to0pa.npc_assembler.impl.block.CompareTextValue;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import net.to0pa.npc_assembler.impl.block.ConvertTextValue;
import net.to0pa.npc_assembler.impl.block.DataValue;
import net.to0pa.npc_assembler.impl.block.IdToSlotValue;
import net.to0pa.npc_assembler.impl.block.SlotNameValue;
import net.to0pa.npc_assembler.impl.block.EntityUuidValue;
import net.to0pa.npc_assembler.impl.block.EditData;
import net.to0pa.npc_assembler.impl.block.EntityPositionValue;
import net.to0pa.npc_assembler.impl.block.ScoreboardValue;
import net.to0pa.npc_assembler.impl.block.Scoreboards;
import net.to0pa.npc_assembler.impl.block.GetBlockValue;
import net.to0pa.npc_assembler.impl.block.RandomValue;
import net.to0pa.npc_assembler.impl.block.MathValue;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.impl.block.TextValue;
import net.to0pa.npc_assembler.impl.block.Wait;
import com.macuguita.assembler_core.api.text.RichText;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

// Editors of the value blocks (the ones that go in the holes of external settings). A value block shows
// its summary as its text.
@ApiStatus.Internal
final class ValueEditors {
    private ValueEditors() {}

    // longest text shown on a Text value block (it grows with its text)
    private static final int TEXT_SHOWN = 18;
    // Logic's check and cross (To0pa's icons)
    private static final BlockEditor.ValueIcon TRUE_ICON = new BlockEditor.ValueIcon(NpcAssembler.id("textures/gui/editor/value_true.png"), 8, 7);
    private static final BlockEditor.ValueIcon FALSE_ICON = new BlockEditor.ValueIcon(NpcAssembler.id("textures/gui/editor/value_false.png"), 8, 7);

    static void register() {
        BlockEditors.register(BlockKinds.BLOCK_VALUE, new BlockEditor<BlockValue>() {
            @Override
            public String summary(BlockValue block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, BlockValue block) {
                // blocks only: the picker lists only blocks and other typed ids are refused
                ((Inspector) panel).blockField("npc_assembler.editor.value", block.item);
            }
        });
        // "Get block at": shows "Block at x y z" while its position isn't external, else block at [x] [y] [z] (holes)
        BlockEditors.register(BlockKinds.GET_BLOCK_VALUE, new BlockEditor<GetBlockValue>() {
            @Override
            public String summary(GetBlockValue block, NpcProgram program) {
                if (program == null && Minecraft.getInstance().screen instanceof EditorScreen editor) {
                    program = editor.program(); // value blocks are drawn without their program
                }
                String prefix = program != null && program.info.relative ? "~" : "";
                return Component.translatable("npc_assembler.editor.get_block_summary",
                        prefix + block.x + " " + prefix + block.y + " " + prefix + block.z).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, GetBlockValue block) {
                ((Inspector) panel).buildGetBlock(block);
            }

            @Override
            public void onCreated(GetBlockValue block) {
                if (Minecraft.getInstance().screen instanceof EditorScreen editor) {
                    Inspector.setToLookedAtBlock(editor.program(), block);
                }
            }
        });
        BlockEditors.register(BlockKinds.ITEM_VALUE, new BlockEditor<ItemValue>() {
            @Override
            public String summary(ItemValue block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, ItemValue block) {
                ((Inspector) panel).itemOnlyField("npc_assembler.editor.value", block.item);
            }
        });
        BlockEditors.register(BlockKinds.TEXT_VALUE, new BlockEditor<TextValue>() {
            @Override
            public String summary(TextValue block, NpcProgram program) {
                String text = RichText.plain(block.text).replace('\n', ' ');
                return text.length() > TEXT_SHOWN ? text.substring(0, TEXT_SHOWN - 1) + "…" : text;
            }

            @Override
            public void buildPanel(BlockPanel panel, TextValue block) {
                panel.displayTextField("npc_assembler.editor.value", block.text, TextValue.MAX_LENGTH, value -> block.text = value);
            }
        });
        BlockEditors.register(BlockKinds.NUMBER_VALUE, new BlockEditor<NumberValue>() {
            @Override
            public String summary(NumberValue block, NpcProgram program) {
                return Inspector.formatSpeed(block.number);
            }

            @Override
            public void buildPanel(BlockPanel panel, NumberValue block) {
                panel.numberField("npc_assembler.editor.value", block.number, value -> block.number = NumberValue.clamp(value));
            }
        });
        BlockEditors.register(BlockKinds.CALCULATION_VALUE, new BlockEditor<CalculationValue>() {
            @Override
            public String summary(CalculationValue block, NpcProgram program) {
                return block.operator.symbol; // drawn between the holes
            }

            @Override
            public void buildPanel(BlockPanel panel, CalculationValue block) {
                panel.choice("npc_assembler.editor.operator", List.of(CalculationValue.Operator.values()), block.operator,
                        value -> Component.translatable(value.translationKey()), value -> block.operator = value);
            }
        });
        // "Math": function [number], the function picked like Calculation's operation. Skin: copy of Calculation's.
        BlockEditors.register(BlockKinds.MATH_VALUE, new BlockEditor<MathValue>() {
            @Override
            public String summary(MathValue block, NpcProgram program) {
                return ""; // its function name and hole are drawn inside it
            }

            @Override
            public void buildPanel(BlockPanel panel, MathValue block) {
                panel.label(Component.translatable("npc_assembler.editor.math_value_help"));
                panel.choice("npc_assembler.editor.math_function", List.of(MathValue.Function.values()), block.function,
                        value -> Component.translatable(value.translationKey()), value -> block.function = value);
            }
        });
        BlockEditors.register(BlockKinds.RANDOM_VALUE, new BlockEditor<RandomValue>() {
            @Override
            public String summary(RandomValue block, NpcProgram program) {
                // shown while min and max are both internal (else the text and holes are drawn inside the block)
                return Component.translatable("npc_assembler.editor.random_value_summary", block.min, block.max).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, RandomValue block) {
                panel.label(Component.translatable("npc_assembler.editor.random_value_help"));
                panel.external(RandomValue.MIN.key());
                panel.intField("npc_assembler.editor.line.random_min", block.min, value -> block.min = RandomValue.clamp(value));
                panel.external(RandomValue.MAX.key());
                panel.intField("npc_assembler.editor.line.random_max", block.max, value -> block.max = RandomValue.clamp(value));
            }
        });
        BlockEditors.register(BlockKinds.MERGE_TEXT_VALUE, new BlockEditor<MergeTextValue>() {
            @Override
            public String summary(MergeTextValue block, NpcProgram program) {
                return ""; // its text and holes are drawn inside it
            }

            @Override
            public void buildPanel(BlockPanel panel, MergeTextValue block) {
                panel.label(Component.translatable("npc_assembler.editor.merge_text_value_help"));
            }
        });
        // "Convert to text": text [any value]. Skin: a copy of the Text value's green texture.
        BlockEditors.register(BlockKinds.CONVERT_TEXT_VALUE, new BlockEditor<ConvertTextValue>() {
            @Override
            public String summary(ConvertTextValue block, NpcProgram program) {
                return ""; // its text and hole are drawn inside it
            }

            @Override
            public void buildPanel(BlockPanel panel, ConvertTextValue block) {
                panel.label(Component.translatable("npc_assembler.editor.convert_text_value_help"));
            }
        });
        // "NPC UUID" / "Player UUID". Skin: copies of the Text value's green texture.
        BlockEditor<EntityUuidValue> uuidEditor = new BlockEditor<>() {
            @Override
            public String summary(EntityUuidValue block, NpcProgram program) {
                return Component.translatable(block.player ? "npc_assembler.editor.player_uuid_value" : "npc_assembler.editor.npc_uuid_value").getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, EntityUuidValue block) {
                panel.label(Component.translatable(block.player ? "npc_assembler.editor.player_uuid_value_help" : "npc_assembler.editor.npc_uuid_value_help"));
            }
        };
        BlockEditors.register(BlockKinds.NPC_UUID_VALUE, uuidEditor);
        BlockEditors.register(BlockKinds.PLAYER_UUID_VALUE, uuidEditor);
        // "Get block name" / "Get item name": name of [block|item]. Skin: copies of the Text value's green texture.
        BlockEditor<SlotNameValue> nameEditor = new BlockEditor<>() {
            @Override
            public String summary(SlotNameValue block, NpcProgram program) {
                return ""; // its text and hole are drawn inside it
            }

            @Override
            public void buildPanel(BlockPanel panel, SlotNameValue block) {
                panel.label(Component.translatable("npc_assembler.editor.slot_name_value_help"));
            }
        };
        BlockEditors.register(BlockKinds.BLOCK_NAME_VALUE, nameEditor);
        BlockEditors.register(BlockKinds.ITEM_NAME_VALUE, nameEditor);
        // "ID to block" / "ID to item": block|item from id [text]. Skins: Get block at's yellow, recoloured to Item's orange.
        BlockEditor<IdToSlotValue> idEditor = new BlockEditor<>() {
            @Override
            public String summary(IdToSlotValue block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, IdToSlotValue block) {
                panel.label(Component.translatable(block.items ? "npc_assembler.editor.id_to_item_value_help" : "npc_assembler.editor.id_to_block_value_help"));
            }
        };
        BlockEditors.register(BlockKinds.ID_TO_BLOCK_VALUE, idEditor);
        BlockEditors.register(BlockKinds.ID_TO_ITEM_VALUE, idEditor);
        BlockEditors.register(BlockKinds.COMPARE_VALUE, new BlockEditor<CompareValue>() {
            @Override
            public String summary(CompareValue block, NpcProgram program) {
                return block.comparison.symbol; // drawn between the holes
            }

            @Override
            public void buildPanel(BlockPanel panel, CompareValue block) {
                panel.choice("npc_assembler.editor.comparison", List.of(CompareValue.Comparison.values()), block.comparison,
                        value -> Component.translatable(value.translationKey()), value -> block.comparison = value);
            }
        });
        BlockEditors.register(BlockKinds.COMPARE_TEXT_VALUE, new BlockEditor<CompareTextValue>() {
            @Override
            public String summary(CompareTextValue block, NpcProgram program) {
                return block.comparison.symbol;
            }

            @Override
            public void buildPanel(BlockPanel panel, CompareTextValue block) {
                panel.choice("npc_assembler.editor.comparison", List.of(CompareTextValue.Comparison.values()), block.comparison,
                        value -> Component.translatable(value.translationKey()), value -> block.comparison = value);
            }
        });
        BlockEditors.register(BlockKinds.COMPARE_BLOCK_VALUE, new BlockEditor<CompareSlotValue>() {
            @Override
            public String summary(CompareSlotValue block, NpcProgram program) {
                return "=";
            }

            @Override
            public void buildPanel(BlockPanel panel, CompareSlotValue block) {
                panel.label(Component.translatable("npc_assembler.editor.compare_block_help"));
            }
        });
        BlockEditors.register(BlockKinds.COMPARE_ITEM_VALUE, new BlockEditor<CompareSlotValue>() {
            @Override
            public String summary(CompareSlotValue block, NpcProgram program) {
                return "=";
            }

            @Override
            public void buildPanel(BlockPanel panel, CompareSlotValue block) {
                panel.toggle("npc_assembler.editor.compare_item_data", block.checkData, value -> block.checkData = value);
            }
        });
        BlockEditors.register(BlockKinds.NOT_VALUE, new BlockEditor<NotValue>() {
            @Override
            public String summary(NotValue block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, NotValue block) {
                panel.label(Component.translatable("npc_assembler.editor.not_help"));
            }
        });
        // "And" / "Or": [logic] and|or [logic]. Skin: copies of the Logic value's blue texture.
        BlockEditor<LogicGateValue> gateEditor = new BlockEditor<>() {
            @Override
            public String summary(LogicGateValue block, NpcProgram program) {
                return ""; // its holes and word are drawn inside it
            }

            @Override
            public void buildPanel(BlockPanel panel, LogicGateValue block) {
                panel.label(Component.translatable(block.and ? "npc_assembler.editor.and_help" : "npc_assembler.editor.or_help"));
            }
        };
        BlockEditors.register(BlockKinds.AND_VALUE, gateEditor);
        BlockEditors.register(BlockKinds.OR_VALUE, gateEditor);
        BlockEditors.register(BlockKinds.IS_EMPTY_VALUE, new BlockEditor<IsEmptyValue>() {
            @Override
            public String summary(IsEmptyValue block, NpcProgram program) {
                return "";
            }

            @Override
            public void buildPanel(BlockPanel panel, IsEmptyValue block) {
                panel.label(Component.translatable("npc_assembler.editor.is_empty_help"));
            }
        });
        // "Entity data": Check entity data as a value. Skin: block_data_value(_logic/_text).png, To0pa's pink block whose left strip
        // has the colour of the value type it returns (Number red, Logic blue and pointy, Text green).
        BlockEditors.register(BlockKinds.DATA_VALUE, new BlockEditor<DataValue>() {
            private final ResourceLocation logicTexture = NpcAssembler.id("textures/gui/editor/block_data_value_logic.png");
            private final ResourceLocation textTexture = NpcAssembler.id("textures/gui/editor/block_data_value_text.png");

            @Override
            public ResourceLocation blockTexture(DataValue block) {
                return switch (block.returns) {
                    case NUMBER -> BlockEditors.texture(block.kind());
                    case LOGIC -> logicTexture;
                    case TEXT -> textTexture;
                };
            }

            @Override
            public String summary(DataValue block, NpcProgram program) {
                String text = block.path;
                if (block.returns == DataValue.Returns.LOGIC) {
                    text += " " + Component.translatable(block.check.translationKey()).getString();
                    if (block.check.needsValue()) {
                        text += " " + block.value;
                    }
                }
                return text.length() > TEXT_SHOWN ? text.substring(0, TEXT_SHOWN - 1) + "…" : text;
            }

            @Override
            public void buildPanel(BlockPanel panel, DataValue block) {
                // changing what it returns pops it out of a hole that takes another type (EditorScreen.markEdited)
                panel.choice("npc_assembler.editor.data_value_returns", List.of(DataValue.Returns.values()), block.returns,
                        value -> Component.translatable(value.translationKey()), value -> {
                            block.returns = value;
                            panel.rebuild();
                        });
                TargetChoice.build(panel, block);
                panel.external(DataValue.PATH_SETTING.key());
                panel.textField("npc_assembler.editor.edit_data_path", block.path, EditData.MAX_PATH_LENGTH, value -> block.path = value);
                if (block.returns == DataValue.Returns.LOGIC) {
                    panel.choice("npc_assembler.editor.data_condition_check", List.of(DataCondition.Check.values()), block.check,
                            value -> Component.translatable(value.translationKey()), value -> {
                                block.check = value;
                                panel.rebuild();
                            });
                    if (block.check.needsValue()) {
                        panel.external(DataValue.VALUE_SETTING.key());
                        panel.textField("npc_assembler.editor.edit_data_value", block.value, EditData.MAX_LENGTH, value -> block.value = value);
                    }
                }
                if (!block.isValid()) {
                    panel.warning(Component.translatable(block.returns == DataValue.Returns.LOGIC
                            ? "npc_assembler.editor.data_condition_invalid" : "npc_assembler.editor.data_value_invalid_path"));
                }
            }
        });
        // "Entity position": one coordinate of the NPC's or player's block. Skin: the Number value's red texture.
        BlockEditors.register(BlockKinds.ENTITY_POSITION_VALUE, new BlockEditor<EntityPositionValue>() {
            @Override
            public ResourceLocation texture(BlockKind kind) {
                return BlockEditors.texture(BlockKinds.NUMBER_VALUE);
            }

            @Override
            public String summary(EntityPositionValue block, NpcProgram program) {
                String who = DataCondition.whoName(block.target);
                EntityPositionValue.Coordinate shown = block.coordinate;
                if (shown == EntityPositionValue.Coordinate.AUTO) {
                    // in a position hole: the coordinate it gives there
                    if (program == null && Minecraft.getInstance().screen instanceof EditorScreen editor) {
                        program = editor.program(); // value blocks are drawn without their program
                    }
                    EntityPositionValue.Hole hole = EntityPositionValue.holeOf(program, block);
                    if (hole != null && hole.axis() != null) {
                        shown = EntityPositionValue.Coordinate.valueOf(hole.axis().name());
                    }
                }
                return Component.translatable("npc_assembler.editor.entity_position_summary." + shown.getSerializedName(), who).getString();
            }

            @Override
            public void buildPanel(BlockPanel panel, EntityPositionValue block) {
                TargetChoice.build(panel, block);
                // Auto only where it has a coordinate to give: loose, or in an x / y / z hole of a position
                EntityPositionValue.Hole hole = Minecraft.getInstance().screen instanceof EditorScreen editor
                        ? EntityPositionValue.holeOf(editor.program(), block) : null;
                boolean auto = hole == null || !hole.notPosition();
                List<EntityPositionValue.Coordinate> coordinates = new ArrayList<>(List.of(EntityPositionValue.Coordinate.values()));
                if (!auto) {
                    coordinates.remove(EntityPositionValue.Coordinate.AUTO);
                    if (block.coordinate == EntityPositionValue.Coordinate.AUTO) {
                        block.coordinate = EntityPositionValue.Coordinate.X;
                    }
                }
                panel.choice("npc_assembler.editor.entity_position_coordinate", coordinates, block.coordinate,
                        value -> Component.translatable(value.translationKey()), value -> {
                            block.coordinate = value;
                            panel.rebuild();
                        });
                panel.label(Component.translatable(block.coordinate == EntityPositionValue.Coordinate.AUTO
                        ? "npc_assembler.editor.entity_position_auto_help" : "npc_assembler.editor.entity_position_help"));
            }
        });
        // "Get score": a scoreboard score as a Number. Skin: block_scoreboard_value.png (To0pa's, red Number strip).
        BlockEditors.register(BlockKinds.SCOREBOARD_VALUE, new BlockEditor<ScoreboardValue>() {
            @Override
            public String summary(ScoreboardValue block, NpcProgram program) {
                String text = Component.translatable("npc_assembler.editor.scoreboard_value_summary." + block.target.getSerializedName(),
                        block.objective).getString();
                return text.length() > TEXT_SHOWN ? text.substring(0, TEXT_SHOWN - 1) + "…" : text;
            }

            @Override
            public void buildPanel(BlockPanel panel, ScoreboardValue block) {
                TargetChoice.build(panel, block);
                panel.external(ScoreboardValue.OBJECTIVE_SETTING.key());
                panel.textField("npc_assembler.editor.scoreboard_objective", block.objective, Scoreboards.MAX_OBJECTIVE_LENGTH,
                        value -> block.objective = value);
                panel.label(Component.translatable("npc_assembler.editor.scoreboard_value_help"));
                if (!block.isValid()) {
                    panel.warning(Component.translatable("npc_assembler.editor.scoreboard_invalid"));
                }
            }
        });
        BlockEditors.register(BlockKinds.BOOLEAN_VALUE, new BlockEditor<BooleanValue>() {
            @Override
            public String summary(BooleanValue block, NpcProgram program) {
                return Component.translatable(block.value ? "npc_assembler.editor.value_true" : "npc_assembler.editor.value_false").getString();
            }

            @Override
            public ValueIcon valueIcon(BooleanValue block) {
                return block.value ? TRUE_ICON : FALSE_ICON;
            }

            @Override
            public void buildPanel(BlockPanel panel, BooleanValue block) {
                panel.choice("npc_assembler.editor.value", List.of(true, false), block.value,
                        value -> Component.translatable(value ? "npc_assembler.editor.value_true" : "npc_assembler.editor.value_false"),
                        value -> block.value = value);
            }
        });
    }
}
