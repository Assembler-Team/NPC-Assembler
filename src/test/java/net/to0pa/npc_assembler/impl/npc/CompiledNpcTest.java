package net.to0pa.npc_assembler.impl.npc;

import net.minecraft.nbt.CompoundTag;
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
}
