package net.to0pa.npc_assembler.impl.block;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockCleanupTest {
    @Test
    void valueTypeAnyRejectsAnyAndEntity() {
        assertFalse(ValueType.ANY.accepts(ValueType.ANY));
        assertFalse(ValueType.ANY.accepts(ValueType.ENTITY));
        assertTrue(ValueType.ANY.accepts(ValueType.NUMBER));
        assertTrue(ValueType.ANY.accepts(ValueType.TEXT));
        assertTrue(ValueType.NUMBER.accepts(ValueType.NUMBER));
        assertFalse(ValueType.NUMBER.accepts(ValueType.TEXT));
    }

    @Test
    void variablesSyncIgnoresEmptyNames() {
        SetVariable unnamedSet = new SetVariable(null, "", ValueType.ANY, false);
        unnamedSet.setInput(SetVariable.VALUE_KEY, new NumberValue(null, 5));
        GetVariable unnamedGet = new GetVariable(null, "", ValueType.ANY, false);

        SetVariable namedSet = new SetVariable(null, "gold", ValueType.ANY, false);
        namedSet.setInput(SetVariable.VALUE_KEY, new NumberValue(null, 10));
        GetVariable namedGet = new GetVariable(null, "gold", ValueType.ANY, false);

        NpcProgram program = new NpcProgram();
        program.script = new ArrayList<>(List.of(unnamedSet, namedSet));
        program.loose.add(new NpcProgram.LooseStack(0, 0, new ArrayList<>(List.of(unnamedGet, namedGet))));

        Map<String, ValueType<?>> locks = Variables.sync(program, Map.of());

        assertFalse(locks.containsKey(Variables.key(Variables.Scope.CHAT, "")));
        assertEquals(ValueType.ANY, unnamedSet.type);
        assertEquals(ValueType.ANY, unnamedGet.type);
        assertEquals(ValueType.NUMBER, namedSet.type);
        assertEquals(ValueType.NUMBER, namedGet.type);
    }

    @Test
    void convertTextPreviewHandlesEmptyHoleAndTimeUnit() {
        ConvertTextValue empty = new ConvertTextValue(null);
        assertEquals("", empty.preview());

        ConvertTextValue seconds = new ConvertTextValue(null);
        seconds.setInput(ConvertTextValue.INPUT.key(), new TimeUnitValue(null, Wait.Unit.SECONDS));
        assertEquals("20", seconds.preview());

        ConvertTextValue whole = new ConvertTextValue(null);
        whole.setInput(ConvertTextValue.INPUT.key(), new NumberValue(null, 42.0));
        assertEquals("42", whole.preview());
    }

    @Test
    void narratorRulesAdaptReachesHiddenSavedBranches() {
        Reward reward = Reward.createDefault();
        reward.limit.max = 0;
        // limit == 0 hides branch 1 from branchCount(), while savedBranchCount() still keeps it
        assertEquals(1, reward.branchCount());
        assertEquals(2, reward.savedBranchCount());

        ScoreboardModify hidden = new ScoreboardModify(null, DataCondition.Target.NPC, "score", ScoreboardModify.Operation.ADD, 1);
        reward.branch(1).add(hidden);

        NarratorRules.adapt(reward);

        assertEquals(DataCondition.Target.PLAYER, hidden.target);
    }

    @Test
    void blockPinTypeRoundTripsInJsonAndNbt() {
        List<BlockPin> pins = List.of(
                BlockPin.ofTypeId("npc_assembler:dialog"),
                BlockPin.ofTypeId("npc_assembler:trade"));

        JsonElement json = BlockPin.LIST_CODEC.encodeStart(JsonOps.INSTANCE, pins).result().orElseThrow();
        List<BlockPin> fromJson = BlockPin.LIST_CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(2, fromJson.size());
        assertTrue(fromJson.get(0).sameContent(pins.get(0)));
        assertTrue(fromJson.get(1).sameContent(pins.get(1)));

        Tag nbt = BlockPin.ENTRIES_CODEC.encodeStart(NbtOps.INSTANCE, pins).result().orElseThrow();
        assertInstanceOf(CompoundTag.class, nbt);
        List<BlockPin> fromNbt = BlockPin.ENTRIES_CODEC.parse(NbtOps.INSTANCE, nbt).result().orElseThrow();
        assertEquals(2, fromNbt.size());
        assertTrue(fromNbt.get(0).sameContent(pins.get(0)));
        assertTrue(fromNbt.get(1).sameContent(pins.get(1)));
    }
}
