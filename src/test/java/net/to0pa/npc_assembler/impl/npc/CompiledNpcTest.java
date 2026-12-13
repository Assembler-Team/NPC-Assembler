package net.to0pa.npc_assembler.impl.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.api.bytecode.ModuleException;
import net.to0pa.npc_assembler.impl.vm.asm.Assembler;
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

        assertEquals(2, saved.getInt("format"));
        assertTrue(saved.contains("module", Tag.TAG_BYTE_ARRAY));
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
        assertTrue(imported.save().contains("module", Tag.TAG_BYTE_ARRAY));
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
        assertEquals("data_condition", root.getList("script", Tag.TAG_COMPOUND).getCompound(0).getString("type"));
        assertSame(root.get("base"), upgraded.get("base"));

        CompoundTag ifBlock = upgraded.getList("script", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("if_condition", ifBlock.getString("type"));
        assertEquals("check1", ifBlock.getString("id"));
        assertEquals(1, ifBlock.getInt("conditions"));
        assertFalse(ifBlock.contains("if"));

        CompoundTag dataValue = ifBlock.getCompound("external").getCompound("condition_0").getCompound("value");
        assertEquals("data_value", dataValue.getString("type"));
        assertEquals("logic", dataValue.getString("returns"));
        assertEquals("uuid", dataValue.getString("target"));
        assertEquals("1234", dataValue.getString("uuid"));
        assertEquals("Tags", dataValue.getString("path"));
        assertEquals("matches", dataValue.getString("check"));
        assertEquals("[\"met\"]", dataValue.getString("value"));
        assertEquals("player_uuid_value",
                dataValue.getCompound("external").getCompound("entity").getCompound("value").getString("type"));

        CompoundTag upgradedNested = ifBlock.getList("if_0", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("if_condition", upgradedNested.getString("type"));
        CompoundTag nestedValue = upgradedNested.getCompound("external").getCompound("condition_0").getCompound("value");
        assertEquals("data_value", nestedValue.getString("type"));
        assertEquals("logic", nestedValue.getString("returns"));
        assertEquals("player", nestedValue.getString("target"));
        assertEquals("Health", nestedValue.getString("path"));
        assertEquals("greater", nestedValue.getString("check"));
        assertEquals("5", nestedValue.getString("value"));

        assertEquals("end", ifBlock.getList("else", Tag.TAG_COMPOUND).getCompound(0).getString("type"));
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
