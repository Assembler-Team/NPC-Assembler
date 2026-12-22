package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Registry;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

// Every built-in block type, registered into NpcAssemblerRegistries#BLOCK_KINDS on class load.
@ApiStatus.Internal
public final class BlockKinds {
    public static final BlockKind DIALOG = builtin("dialog", Dialog::read, Dialog::createDefault, BlockCategories.BASIC);
    public static final BlockKind TRADE = builtin("trade", Trade::read, Trade::createDefault, BlockCategories.BASIC);
    public static final BlockKind END = builtin("end", (id, input) -> new End(id), () -> new End(null), BlockCategories.BASIC, BlockKind.Builder::cap);
    // not in the palette: added by the NPC block's "Add trigger" button
    public static final BlockKind TRIGGER = builtin("trigger", TriggerBlock::read, TriggerBlock::createDefault, null);
    public static final BlockKind ITEM_REQUEST = builtin("item_request", ItemRequest::read, ItemRequest::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind REWARD = builtin("reward", Reward::read, Reward::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind COMMAND = builtin("command", Command::read, Command::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind WALK = builtin("walk", Walk::read, Walk::createDefault, BlockCategories.BASIC, BlockKind.Builder::needsEntity);
    public static final BlockKind WAIT = builtin("wait", Wait::read, Wait::createDefault, BlockCategories.BASIC);
    public static final BlockKind SOUND = builtin("sound", Sound::read, Sound::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.EFFECT));
    public static final BlockKind PARTICLE = builtin("particle", Particle::read, Particle::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.EFFECT));
    public static final BlockKind EDIT_EQUIPMENT = builtin("edit_equipment", EditEquipment::read, EditEquipment::createDefault, BlockCategories.BASIC, BlockKind.Builder::needsEntity);
    public static final BlockKind EDIT_DATA = builtin("edit_data", EditData::read, EditData::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ENTITY_DATA).needsEntity());
    public static final BlockKind DATA_VALUE = builtin("data_value", DataValue::read, DataValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ENTITY_DATA));
    public static final BlockKind SCOREBOARD_MODIFY = builtin("scoreboard_modify", ScoreboardModify::read, ScoreboardModify::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.SCOREBOARD));
    public static final BlockKind SCOREBOARD_VALUE = builtin("scoreboard_value", ScoreboardValue::read, ScoreboardValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.SCOREBOARD));
    public static final BlockKind ENTITY_POSITION_VALUE = builtin("entity_position_value", EntityPositionValue::read, EntityPositionValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ENTITY_DATA));
    public static final BlockKind NPC_UUID_VALUE = builtin("npc_uuid_value", EntityUuidValue::readNpc, EntityUuidValue::createNpc, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ENTITY_DATA).needsEntity());
    public static final BlockKind PLAYER_UUID_VALUE = builtin("player_uuid_value", EntityUuidValue::readPlayer, EntityUuidValue::createPlayer, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ENTITY_DATA));
    public static final BlockKind IF_CONDITION = builtin("if_condition", IfCondition::read, IfCondition::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind BOOLEAN_VALUE = builtin("boolean_value", BooleanValue::read, BooleanValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind NOT_VALUE = builtin("not_value", NotValue::read, NotValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind AND_VALUE = builtin("and_value", LogicGateValue::readAnd, LogicGateValue::createAnd, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind OR_VALUE = builtin("or_value", LogicGateValue::readOr, LogicGateValue::createOr, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind IS_EMPTY_VALUE = builtin("is_empty_value", IsEmptyValue::read, IsEmptyValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.LOGIC));
    public static final BlockKind SET_VARIABLE = builtin("set_variable", SetVariable::read, SetVariable::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.VARIABLES));
    public static final BlockKind GET_VARIABLE = builtin("get_variable", GetVariable::read, GetVariable::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.VARIABLES));
    public static final BlockKind SET_GLOBAL_VARIABLE = builtin("set_global_variable", SetVariable::readGlobal, SetVariable::createGlobal, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.VARIABLES));
    public static final BlockKind GET_GLOBAL_VARIABLE = builtin("get_global_variable", GetVariable::readGlobal, GetVariable::createGlobal, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.VARIABLES));
    public static final BlockKind RANDOM_OUTPUT = builtin("random_output", RandomOutput::read, RandomOutput::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind LOOP = builtin("loop", Loop::read, Loop::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    // last in Chat: the palette lists blocks in this order
    public static final BlockKind GOTO = builtin("goto", Goto::read, () -> new Goto(null, ""), BlockCategories.ADVANCED, builder -> builder.cap().subcategory(BlockCategories.CHAT));
    public static final BlockKind APPENDIX_START = builtin("appendix_start", AppendixStart::read, () -> new AppendixStart(null, ""), BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind GOTO_APPENDIX = builtin("goto_appendix", GotoAppendix::read, () -> new GotoAppendix(null, ""), BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.CHAT));
    public static final BlockKind WORLD_INTERACTION = builtin("world_interaction", WorldInteraction::read, WorldInteraction::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.WORLD));
    public static final BlockKind PLACE_BLOCK = builtin("place_block", PlaceBlock::read, PlaceBlock::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.WORLD));
    public static final BlockKind DESTROY_BLOCK = builtin("destroy_block", DestroyBlock::read, DestroyBlock::createDefault, BlockCategories.ADVANCED, builder -> builder.subcategory(BlockCategories.WORLD));
    public static final BlockKind NUMBER_VALUE = builtin("number_value", NumberValue::read, NumberValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.NUMBERS));
    public static final BlockKind CALCULATION_VALUE = builtin("calculation_value", CalculationValue::read, CalculationValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.NUMBERS));
    public static final BlockKind MATH_VALUE = builtin("math_value", MathValue::read, MathValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.NUMBERS));
    public static final BlockKind RANDOM_VALUE = builtin("random_value", RandomValue::read, RandomValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.NUMBERS));
    public static final BlockKind COMPARE_VALUE = builtin("compare_value", CompareValue::read, CompareValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.NUMBERS));
    public static final BlockKind TEXT_VALUE = builtin("text_value", TextValue::read, TextValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.TEXT));
    public static final BlockKind MERGE_TEXT_VALUE = builtin("merge_text_value", MergeTextValue::read, MergeTextValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.TEXT));
    public static final BlockKind COMPARE_TEXT_VALUE = builtin("compare_text_value", CompareTextValue::read, CompareTextValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.TEXT));
    public static final BlockKind CONVERT_TEXT_VALUE = builtin("convert_text_value", ConvertTextValue::read, ConvertTextValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.TEXT));
    public static final BlockKind BLOCK_VALUE = builtin("block_value", BlockValue::read, BlockValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.BLOCKS));
    public static final BlockKind GET_BLOCK_VALUE = builtin("get_block_value", GetBlockValue::read, GetBlockValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.BLOCKS));
    public static final BlockKind COMPARE_BLOCK_VALUE = builtin("compare_block_value", CompareSlotValue::readBlocks, CompareSlotValue::createBlocks, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.BLOCKS));
    public static final BlockKind BLOCK_NAME_VALUE = builtin("block_name_value", SlotNameValue::readBlock, SlotNameValue::createBlock, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.BLOCKS));
    public static final BlockKind ID_TO_BLOCK_VALUE = builtin("id_to_block_value", IdToSlotValue::readBlock, IdToSlotValue::createBlock, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.BLOCKS));
    public static final BlockKind ITEM_VALUE = builtin("item_value", ItemValue::read, ItemValue::createDefault, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ITEMS));
    public static final BlockKind COMPARE_ITEM_VALUE = builtin("compare_item_value", CompareSlotValue::readItems, CompareSlotValue::createItems, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ITEMS));
    public static final BlockKind ITEM_NAME_VALUE = builtin("item_name_value", SlotNameValue::readItem, SlotNameValue::createItem, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ITEMS));
    public static final BlockKind ID_TO_ITEM_VALUE = builtin("id_to_item_value", IdToSlotValue::readItem, IdToSlotValue::createItem, BlockCategories.DATA, builder -> builder.subcategory(BlockCategories.ITEMS));

    static {
        // what a setting turned external starts with in its hole: a value block holding the setting's value
        ValueType.NUMBER.setValueBlock(NUMBER_VALUE, value -> new NumberValue(null, value));
        ValueType.BOOLEAN.setValueBlock(BOOLEAN_VALUE, value -> new BooleanValue(null, value));
        ValueType.TEXT.setValueBlock(TEXT_VALUE, value -> new TextValue(null, value));
        BlockValue.TYPE.setValueBlock(BLOCK_VALUE, value -> new BlockValue(null, value.copy()));
        ItemValue.TYPE.setValueBlock(ITEM_VALUE, value -> new ItemValue(null, value.copy()));
    }

    private BlockKinds() {}

    private static BlockKind builtin(String path, BiFunction<String, ValueInput, ? extends Program> reader,
                                     Supplier<? extends Program> factory, BlockCategory category) {
        return builtin(path, reader, factory, category, builder -> {
        });
    }

    private static BlockKind builtin(String path, BiFunction<String, ValueInput, ? extends Program> reader,
                                     Supplier<? extends Program> factory, BlockCategory category,
                                     Consumer<BlockKind.Builder> customize) {
        BlockKind.Builder builder = BlockKind.builder(reader, factory).category(category);
        customize.accept(builder);
        return Registry.register(NpcAssemblerRegistries.BLOCK_KINDS, NpcAssembler.id(path), builder.build());
    }

    public static void init() {}
}
