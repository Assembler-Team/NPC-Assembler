package net.to0pa.npc_assembler.impl.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import com.macuguita.npcasm.BytecodeModule;
import com.macuguita.npcasm.ModuleException;
import com.macuguita.npcasm.asm.Assembler;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Blocks cannot be saved without the block registry, so these programs have none.
class CompiledNpcTest {
    private static NpcProgram named(String name) {
        NpcProgram program = new NpcProgram();
        program.info.name = name;
        program.baseX = 7;
        return program;
    }

    @Test
    void savesAModuleWithTheBlocksInside() {
        CompoundTag saved = CompiledNpc.compile(named("Bob")).save();

        assertEquals(2, (int) NbtAccess.number(saved, "format", 0));
        assertTrue(saved.get("module") instanceof ByteArrayTag);
        assertFalse(saved.contains("script"));
        CompiledNpc loaded = CompiledNpc.load(saved);
        assertEquals("Bob", loaded.info().name);
        assertEquals(7, loaded.program().baseX);
        loaded.link();
    }

    @Test
    void settingsChangeWithoutCompilingAgain() {
        CompiledNpc npc = CompiledNpc.compile(named("Bob"));
        CompiledNpc copy = npc.copy();
        copy.info().name = "Alice";

        assertEquals("Bob", npc.info().name);
        assertEquals("Alice", CompiledNpc.load(copy.save()).program().info.name);
    }

    @Test
    void importsAnOldProgram() {
        CompiledNpc imported = CompiledNpc.load(named("Old").save());

        assertEquals("Old", imported.info().name);
        assertEquals(7, imported.program().baseX);
        assertTrue(imported.save().get("module") instanceof ByteArrayTag);
    }

    @Test
    void dumpsWithoutTheSectionsForTheEditor() {
        String listing = CompiledNpc.compile(named("Bob")).disassemble();

        assertTrue(listing.contains(".func interact"));
        assertFalse(listing.contains(".custom"));
    }

    @Test
    void copiesShareTheLastFailure() {
        CompiledNpc npc = CompiledNpc.compile(named("Bob"));
        npc.copy().recordFailure(new CompiledNpc.Failure(List.of(0), "boom"));

        assertEquals("boom", npc.lastFailure().orElseThrow().message());
        assertTrue(CompiledNpc.compile(named("Bob")).lastFailure().isEmpty());
    }

    @Test
    void aProgramThatOnlyTalksIsNotPrivileged() {
        assertFalse(CompiledNpc.compile(named("Bob")).isPrivileged());
    }

    @Test
    void takesAModuleWrittenWithoutBlocks() {
        BytecodeModule module = Assembler.assemble("""
                .entry interact interact
                .custom "source.mylang" "aGk="
                .func interact
                    HALT
                """);
        CompiledNpc npc = CompiledNpc.fromModule(new NpcInfo(), module);

        assertFalse(npc.hasBlocks());
        CompiledNpc loaded = CompiledNpc.load(npc.save());
        assertEquals("source.mylang", loaded.module().customSections().get(0).name());
        assertTrue(loaded.program().script.isEmpty());
    }

    @Test
    void anEditorSourceIsLeftOutOfAModule() {
        BytecodeModule module = CompiledNpc.compile(named("Bob")).module();

        assertFalse(CompiledNpc.fromModule(new NpcInfo(), module).hasBlocks());
    }

    @Test
    void refusesAModuleWithoutTheInteractEntry() {
        BytecodeModule module = Assembler.assemble("""
                .entry tick tick
                .func tick
                    HALT
                """);

        assertThrows(ModuleException.class, () -> CompiledNpc.fromModule(new NpcInfo(), module));
    }

    @Test
    void aBrokenModuleIsNotTakenForAnOldProgram() {
        CompoundTag saved = CompiledNpc.compile(named("Bob")).save();
        saved.putString("module", "not bytes");

        assertThrows(RuntimeException.class, () -> CompiledNpc.load(saved));
    }

    @Test
    void upgradesLegacyDataConditionBlocksInNbt() {
        CompoundTag nested = new CompoundTag();
        nested.putString("type", "npc_assembler:data_condition");
        nested.putString("target", "player");
        nested.putString("path", "Health");
        nested.putString("check", "greater");
        nested.putString("value", "5");

        CompoundTag endBlock = new CompoundTag();
        endBlock.putString("type", "end");

        CompoundTag entityBlock = new CompoundTag();
        entityBlock.putString("type", "player_uuid_value");
        CompoundTag entitySlot = new CompoundTag();
        entitySlot.put("value", entityBlock);
        CompoundTag outerExternal = new CompoundTag();
        outerExternal.put("entity", entitySlot);

        CompoundTag legacy = new CompoundTag();
        legacy.putString("type", "data_condition");
        legacy.putString("id", "check1");
        legacy.putString("target", "uuid");
        legacy.putString("uuid", "1234");
        legacy.putString("path", "Tags");
        legacy.putString("check", "matches");
        legacy.putString("value", "[\"met\"]");
        legacy.put("external", outerExternal);
        ListTag ifBranch = new ListTag();
        ifBranch.add(nested);
        legacy.put("if", ifBranch);
        ListTag elseBranch = new ListTag();
        elseBranch.add(endBlock);
        legacy.put("else", elseBranch);

        CompoundTag root = new CompoundTag();
        root.putInt("format", 1);
        root.putIntArray("base", new int[]{40, 30});
        ListTag script = new ListTag();
        script.add(legacy);
        root.put("script", script);

        CompoundTag upgraded = (CompoundTag) LegacyProgramImport.upgradeBlocks(NbtOps.INSTANCE, root);

        // original tag is untouched
        assertEquals("data_condition", NbtAccess.string(NbtAccess.compound(NbtAccess.compounds(root, "script"), 0), "type"));
        assertSame(root.get("base"), upgraded.get("base"));

        CompoundTag ifBlock = NbtAccess.compound(NbtAccess.compounds(upgraded, "script"), 0);
        assertEquals("if_condition", NbtAccess.string(ifBlock, "type"));
        assertEquals("check1", NbtAccess.string(ifBlock, "id"));
        assertEquals(1, (int) NbtAccess.number(ifBlock, "conditions", 0));
        assertFalse(ifBlock.contains("if"));

        CompoundTag dataValue = NbtAccess.compound(NbtAccess.compound(NbtAccess.compound(ifBlock, "external"), "condition_0"), "value");
        assertEquals("data_value", NbtAccess.string(dataValue, "type"));
        assertEquals("logic", NbtAccess.string(dataValue, "returns"));
        assertEquals("uuid", NbtAccess.string(dataValue, "target"));
        assertEquals("1234", NbtAccess.string(dataValue, "uuid"));
        assertEquals("Tags", NbtAccess.string(dataValue, "path"));
        assertEquals("matches", NbtAccess.string(dataValue, "check"));
        assertEquals("[\"met\"]", NbtAccess.string(dataValue, "value"));
        assertEquals("player_uuid_value",
                NbtAccess.string(NbtAccess.compound(NbtAccess.compound(NbtAccess.compound(dataValue, "external"), "entity"), "value"), "type"));

        CompoundTag upgradedNested = NbtAccess.compound(NbtAccess.compounds(ifBlock, "if_0"), 0);
        assertEquals("if_condition", NbtAccess.string(upgradedNested, "type"));
        CompoundTag nestedValue = NbtAccess.compound(NbtAccess.compound(NbtAccess.compound(upgradedNested, "external"), "condition_0"), "value");
        assertEquals("data_value", NbtAccess.string(nestedValue, "type"));
        assertEquals("logic", NbtAccess.string(nestedValue, "returns"));
        assertEquals("player", NbtAccess.string(nestedValue, "target"));
        assertEquals("Health", NbtAccess.string(nestedValue, "path"));
        assertEquals("greater", NbtAccess.string(nestedValue, "check"));
        assertEquals("5", NbtAccess.string(nestedValue, "value"));

        assertEquals("end", NbtAccess.string(NbtAccess.compound(NbtAccess.compounds(ifBlock, "else"), 0), "type"));
    }

    @Test
    void upgradesLegacyDataConditionBlocksInJsonAndLeavesCurrentProgramsUntouched() {
        JsonElement json = JsonParser.parseString("""
                {
                  "format": 1,
                  "script": [
                    {
                      "type": "data_condition",
                      "path": "{}.Glowing",
                      "check": "matches",
                      "value": "1b",
                      "if": [{ "type": "end" }],
                      "else": []
                    }
                  ]
                }
                """);

        JsonElement upgraded = LegacyProgramImport.upgradeBlocks(JsonOps.INSTANCE, json);
        var ifBlock = upgraded.getAsJsonObject().getAsJsonArray("script").get(0).getAsJsonObject();
        assertEquals("if_condition", ifBlock.get("type").getAsString());
        assertEquals(1, ifBlock.get("conditions").getAsInt());
        var dataValue = ifBlock.getAsJsonObject("external").getAsJsonObject("condition_0").getAsJsonObject("value");
        assertEquals("data_value", dataValue.get("type").getAsString());
        assertEquals("logic", dataValue.get("returns").getAsString());
        assertEquals("{}.Glowing", dataValue.get("path").getAsString());
        assertEquals("end", ifBlock.getAsJsonArray("if_0").get(0).getAsJsonObject().get("type").getAsString());

        CompoundTag clean = named("Clean").save();
        assertSame(clean, LegacyProgramImport.upgradeBlocks(NbtOps.INSTANCE, clean));
    }
}
