package net.to0pa.npc_assembler.impl.compiler;

import net.minecraft.nbt.CompoundTag;
import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DebugMarksTest {
    @Test
    void theInnermostBlockOfAnInstructionIsFound() throws IOException {
        Code code = new Code();
        code.mark(List.of(0));
        code.host(0, "dialog.end", 0);
        code.mark(List.of(0, 1, 0));
        code.host(0, "dialog.end", 0);
        code.mark(List.of(0));
        code.host(0, "dialog.end", 0);
        code.mark(List.of());
        BytecodeModule module = code.build();
        CompoundTag section = Packets.decompress(module.customSections().get(0).data());

        List<Optional<List<Integer>>> found = new ArrayList<>();
        for (int pc = 0; pc < module.functions().get(0).code().length; pc++) {
            found.add(DebugMarks.blockAt(section, pc));
        }
        assertEquals(List.of(Optional.of(List.of(0)), Optional.of(List.of(0, 1, 0)), Optional.of(List.of(0))),
                found.subList(0, 3));
        assertEquals(Optional.empty(), DebugMarks.blockAt(section, found.size()));
    }
}
