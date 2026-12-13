package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.vm.Limits;
import net.to0pa.npc_assembler.impl.vm.Vm;
import net.to0pa.npc_assembler.impl.vm.asm.Assembler;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.LinkedModule;
import net.to0pa.npc_assembler.impl.vm.VmFault;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.abort;

class BuiltinHostTest {
    private static String reward() {
        try (InputStream in = Objects.requireNonNull(BuiltinHostTest.class.getResourceAsStream("/vm/reward.npcasm"))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ProgramRun<FakeContext> start(FakeContext context, String body) {
        ProgramRun<FakeContext> run = FakeContext.run(".entry interact main\n.func main\n" + body + "\nHALT", context);
        run.start("interact");
        return run;
    }

    @Test
    void memoryOutlivesTheDialog() {
        FakeContext context = new FakeContext();
        start(context, """
                LOADK r1, "name"
                LOADK r2, "Alex"
                HOST r0, npc_assembler:memory.set/2
                LOADK r1, "wins"
                HOST r0, npc_assembler:memory.add/1
                LOADK r2, 2.5
                HOST r0, npc_assembler:memory.add/2
                LOADK r1, "open"
                LOADB r2, true
                HOST r0, npc_assembler:memory.set_shared/2
                """);
        assertEquals("Alex", context.playerMemory().text("name"));
        assertEquals(3.5, context.playerMemory().number("wins"));
        assertTrue(context.sharedMemory().flag("open"));
        assertNull(context.playerMemory().flag("open"));

        start(context, """
                LOADK r1, "name"
                LOADNIL r2, 0
                HOST r0, npc_assembler:memory.set/2
                """);
        assertNull(context.playerMemory().text("name"));
    }

    @Test
    void memoryCannotGrowWithoutLimit() {
        FakeContext context = new FakeContext();
        for (int i = 0; i < 256; i++) {
            context.playerMemory().set("key" + i, i);
        }
        context.playerMemory().set("key0", 1);

        assertThrows(VmFault.class, () -> context.playerMemory().set("one more", 1));
        assertThrows(VmFault.class, () -> context.sharedMemory().set("x".repeat(129), 1));
        assertThrows(VmFault.class, () -> context.sharedMemory().set("x", "y".repeat(1025)));
    }

    @Test
    void giftIsGivenOncePerPlayer() {
        FakeContext context = new FakeContext();
        ProgramRun<FakeContext> first = FakeContext.run(reward(), context);
        assertEquals(Vm.Status.SUSPENDED, first.start("interact"));
        assertFalse(first.answer(-1));
        assertFalse(first.answer(2));
        first.tick();
        assertTrue(first.answer(0));
        assertEquals(Vm.Status.DONE, first.status());
        assertFalse(first.answer(0));
        assertEquals(List.of("dialog [Hey, ${player}] [Gift, Bye]", "give 3", "popup GIFT 3"), context.log);

        context.log.clear();
        ProgramRun<FakeContext> again = FakeContext.run(reward(), context);
        again.start("interact");
        again.answer(0);
        assertEquals(Vm.Status.DONE, again.status());
        assertEquals(List.of("dialog [Hey, ${player}] [Gift, Bye]"), context.log);
    }

    @Test
    void waitTakesItsTicks() {
        FakeContext context = new FakeContext();
        ProgramRun<FakeContext> run = FakeContext.run(reward(), context);
        run.start("interact");
        run.answer(1);
        assertEquals("hide false", context.log.get(1));
        run.tick();
        run.tick();
        assertFalse(run.answer(0), "nothing to answer while waiting");
        assertEquals(2, context.log.size());
        run.tick();
        assertEquals("dialog [See you] []", context.log.get(2));
        // a dialog without answers is closed by reading it, whatever the client sends
        assertTrue(run.answer(99));
        assertEquals(Vm.Status.DONE, run.status());
    }

    @Test
    void standardFunctions() {
        FakeContext context = new FakeContext();
        ProgramRun<FakeContext> run = start(context, """
                LOADK r1, -2.5
                HOST r0, std:floor/1
                SETV r0, $floor
                HOST r0, std:ceil/1
                SETV r0, $ceil
                LOADK r1, 2.5
                HOST r0, std:round/1
                SETV r0, $round
                GETV r2, $floor
                GETV r3, $ceil
                GETV r4, $round
                LOADK r5, " "
                MOVE r6, r5
                MOVE r7, r4
                MOVE r5, r3
                MOVE r4, r6
                MOVE r3, r2
                CONCAT r2, r3, 3
                MOVE r3, r6
                MOVE r4, r7
                CONCAT r1, r2, 3
                PACK r1, r1, 1
                HOST r0, npc_assembler:dialog.show/1""");
        assertEquals(List.of("dialog [-3 -2 3] []"), context.log, () -> String.valueOf(run.error().orElse(null)));
    }

    @Test
    void takingItemsIsAllOrNothing() {
        FakeContext context = new FakeContext();
        context.carried = 2;
        start(context, """
                LOADK r1, "minecraft:emerald"
                LOADI r2, 3
                HOST r0, npc_assembler:item.of/2
                MOVE r5, r0
                MOVE r1, r5
                HOST r0, npc_assembler:inv.take/1
                JMPIF r0, done
                MOVE r1, r5
                LOADK r2, "missing"
                HOST r0, npc_assembler:inv.popup/2
                done:""");
        assertEquals(2, context.carried);
        assertEquals(List.of("popup MISSING 3"), context.log);
    }

    @Test
    void dialogLimitsAreChecked() {
        FakeContext context = new FakeContext();
        ProgramRun<FakeContext> tooMany = start(context, """
                LOADK r2, "a"
                PACK r1, r2, 1
                MOVE r3, r2
                MOVE r4, r2
                MOVE r5, r2
                MOVE r6, r2
                MOVE r7, r2
                MOVE r8, r2
                PACK r2, r2, 7
                HOST r0, npc_assembler:dialog.show/2""");
        assertTrue(tooMany.error().orElseThrow().message().contains("at most 6 answers"));
        ProgramRun<FakeContext> badKey = start(context, """
                LOADK r2, "a"
                PACK r1, r2, 1
                PACK r2, r2, 1
                LOADK r4, "space"
                PACK r3, r4, 1
                HOST r0, npc_assembler:dialog.show/3""");
        assertTrue(badKey.error().orElseThrow().message().contains("unknown shortcut key"));
        assertTrue(context.log.isEmpty());
    }

    @Test
    void fuelLimitStopsAProgram() {
        LinkedModule<FakeContext> module = LinkedModule.link(
                Assembler.assemble(".entry interact main\n.func main\nNOP\nNOP\nNOP\nHALT"), FakeContext.REGISTRY,
                Effect.WRITE, Limits.builder().fuel(3).build());
        assertEquals(Vm.Status.FAILED, new ProgramRun<>(module, new FakeContext()).start("interact"));
    }

    @Test
    void nonsenseLimitsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Limits.builder().fuel(0).build());
        assertThrows(IllegalArgumentException.class, () -> Limits.builder().maxRegisters(251).build());
        assertThrows(IllegalArgumentException.class, () -> Limits.builder().maxListSize(1_000_000).build());
    }

    @Test
    void theGameLoadsTheSample() {
        try {
            // linking decodes the item constant with the real codec
            LinkedModule<MinecraftHostContext> module = LinkedModule.link(Assembler.assemble(reward()),
                    MinecraftHost.registry(), Effect.WRITE, NpcConfig.get().vmLimits());
            assertEquals(Effect.WRITE, module.effect());
        } catch (NoClassDefFoundError e) {
            // Forge and NeoForge run tests without Minecraft's libraries: this is only checked on Fabric
            abort("Minecraft is not on the test classpath: " + e.getMessage());
        }
    }
}
