package net.to0pa.npc_assembler.impl.npc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.to0pa.npc_assembler.api.NpcProgram;
import org.junit.jupiter.api.Test;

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
    void aBrokenModuleIsNotTakenForAnOldProgram() {
        CompoundTag saved = CompiledNpc.compile(named("Bob")).save();
        saved.putString("module", "not bytes");

        assertThrows(RuntimeException.class, () -> CompiledNpc.load(saved));
    }
}
