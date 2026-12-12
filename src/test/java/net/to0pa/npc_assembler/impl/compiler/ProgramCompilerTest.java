package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.impl.vm.Vm;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.abort;

/**
 * Block programs compiled and run, with everything the game would do written down instead.
 */
class ProgramCompilerTest {
    @BeforeAll
    static void needsMinecraft() {
        try {
            new FakeSession().start(program(say("hi")));
        } catch (NoClassDefFoundError e) {
            // Forge and NeoForge run tests without Minecraft's libraries: this is only checked on Fabric
            abort("Minecraft is not on the test classpath: " + e.getMessage());
        }
    }

    private static NpcProgram program(Program... blocks) {
        NpcProgram program = new NpcProgram();
        program.script = new ArrayList<>(List.of(blocks));
        return program;
    }

    @Test
    void aVeryLongProgramRuns() {
        // more instructions than a conditional jump can skip, in an output that is skipped
        Program[] many = new Program[8_000];
        Arrays.setAll(many, i -> say("line " + i));
        FakeSession session = new FakeSession().start(program(say("start", answer("skip"), answer("read", many)), say("end")));
        session.answer(0);
        assertEquals("dialog end", session.log.get(1));
    }

    private static Dialog say(String text, Dialog.Answer... answers) {
        return new Dialog(null, List.of(text), List.of(answers));
    }

    private static Dialog.Answer answer(String text, Program... body) {
        return new Dialog.Answer(text, ShortcutKey.NONE, List.of(body));
    }

    private static <T> Program fill(Program block, ExternalSetting<T> setting, ValueBlock<T> value) {
        block.setInput(setting.key(), value);
        return block;
    }

    @Test
    void anAnswerRunsItsBlocksAndGoesOn() {
        FakeSession session = new FakeSession().start(program(
                say("Hello ${player}", answer("Yes", say("yes")), answer("No", say("no"))),
                say("bye")));
        assertEquals(List.of("dialog Hello Alex [Yes, No]"), session.log);
        session.answer(7); // not an answer: ignored
        session.answer(1);
        assertEquals("dialog no more", session.log.get(1));
        session.answer(0);
        assertEquals("dialog bye", session.log.get(2));
        session.answer(0);
        assertEquals(Vm.Status.DONE, session.status());
    }

    @Test
    void skipToDialogCanJumpIntoAnOutput() {
        Dialog inside = say("inside");
        inside.id = "inside";
        FakeSession session = new FakeSession().start(program(
                new Goto(null, "inside"),
                say("skipped", answer("A", say("also skipped"), inside, say("after inside"))),
                say("end")));
        assertEquals("dialog inside more", session.log.get(0));
        session.answer(0);
        session.answer(0);
        assertEquals(List.of("dialog inside more", "dialog after inside more", "dialog end"), session.log);
    }

    @Test
    void endStopsAndAMissingTargetToo() {
        assertEquals(Vm.Status.DONE, new FakeSession().start(program(new End(null), say("no"))).status());
        FakeSession session = new FakeSession().start(program(new Goto(null, "nowhere"), say("no")));
        assertEquals(Vm.Status.DONE, session.status());
        assertTrue(session.log.isEmpty());
    }

    @Test
    void aLoopWithoutADialogIsStopped() {
        Goto loop = new Goto("loop", "loop");
        FakeSession session = new FakeSession().start(program(loop));
        assertEquals(Vm.Status.FAILED, session.run.status());
    }

    @Test
    void valueBlocksDecideWhichOutputRuns() {
        // if (2 + 3) * 2 = 10 ... else if not true ... else
        CalculationValue sum = new CalculationValue(null, CalculationValue.Operator.ADD);
        fill(sum, TwoNumberValue.FIRST, new NumberValue(null, 2));
        fill(sum, TwoNumberValue.SECOND, new NumberValue(null, 3));
        CalculationValue twice = new CalculationValue(null, CalculationValue.Operator.MULTIPLY);
        fill(twice, TwoNumberValue.FIRST, sum);
        fill(twice, TwoNumberValue.SECOND, new NumberValue(null, 2));
        CompareValue isTen = new CompareValue(null, CompareValue.Comparison.EQUAL);
        fill(isTen, TwoNumberValue.FIRST, twice);
        fill(isTen, TwoNumberValue.SECOND, new NumberValue(null, 10));

        IfCondition condition = new IfCondition(null, 2);
        fill(condition, IfCondition.condition(0), isTen);
        condition.branches.get(0).add(say("ten"));
        condition.branches.get(2).add(say("else"));
        assertEquals("dialog ten", new FakeSession().start(program(condition)).log.get(0));

        isTen.comparison = CompareValue.Comparison.LESS;
        assertEquals("dialog else", new FakeSession().start(program(condition)).log.get(0));
    }

    @Test
    void textValuesFillAPage() {
        MergeTextValue merged = new MergeTextValue(null);
        fill(merged, MergeTextValue.FIRST, new TextValue(null, "Hi "));
        fill(merged, MergeTextValue.SECOND, new TextValue(null, "${player}"));
        assertEquals("dialog Hi Alex",
                new FakeSession().start(program(fill(say("own"), Dialog.pageSetting(0), merged))).log.get(0));
        // an empty hole keeps what was typed
        Dialog empty = say("own");
        empty.setExternal(Dialog.pageSetting(0).key(), true);
        assertEquals("dialog own", new FakeSession().start(program(empty)).log.get(0));
    }

    @Test
    void randomOutputRunsOneOutput() {
        RandomOutput random = new RandomOutput(null, 3);
        for (int i = 0; i < 3; i++) {
            random.branch(i).add(say("output " + i));
        }
        for (int i = 0; i < 20; i++) {
            FakeSession session = new FakeSession().start(program(random, say("after")));
            session.answer(0);
            assertEquals(2, session.log.size());
            assertTrue(session.log.get(0).startsWith("dialog output"));
            assertEquals("dialog after", session.log.get(1));
        }
    }

    @Test
    void aRewardIsGivenUpToItsLimit() {
        Reward reward = new Reward("reward", new ItemSpec("minecraft:emerald", 3, null),
                new UseLimit(1, UseLimit.Scope.PER_PLAYER));
        reward.branches.get(0).add(say("given"));
        reward.branches.get(1).add(say("claimed"));
        FakeSession session = new FakeSession().start(program(reward));
        assertEquals(List.of("give 3", "popup GIFT 3", "dialog given"), session.log);

        FakeSession again = new FakeSession();
        again.playerMemory().set("limit:reward", 1);
        again.start(program(reward));
        assertEquals(List.of("dialog claimed"), again.log);
    }

    private static ItemRequest request(boolean consume) {
        ItemRequest request = new ItemRequest("request", new ItemSpec("minecraft:emerald", 2, null), consume,
                new UseLimit(1, UseLimit.Scope.PER_PLAYER));
        request.branches.get(0).add(say("ok"));
        request.branches.get(1).add(say("not ok"));
        request.branches.get(2).add(say("done"));
        return request;
    }

    @Test
    void anItemRequestAsksBeforeTaking() {
        FakeSession missing = new FakeSession().start(program(request(true)));
        assertEquals(List.of("popup MISSING 2", "dialog not ok"), missing.log);

        FakeSession session = new FakeSession();
        session.carried = 5;
        session.start(program(request(true)));
        assertEquals(List.of("popup HAS_ITEMS 2", "dialog Give 2 Emerald? [Yes, No]"), session.log);
        session.answer(0);
        assertEquals(List.of("take 2", "dialog ok"), session.log.subList(2, 4));
        assertEquals(1.0, session.playerMemory().number("limit:request"));
        assertEquals(1.0, session.sharedMemory().number("limit:request"));

        FakeSession no = new FakeSession();
        no.carried = 5;
        no.start(program(request(true)));
        no.answer(1);
        assertEquals("dialog not ok", no.log.get(2));
        assertEquals(5, no.carried);

        no.playerMemory().set("limit:request", 1);
        no.log.clear();
        no.start(program(request(true)));
        assertEquals(List.of("dialog done"), no.log);
    }

    @Test
    void anItemRequestThatKeepsTheItemsDoesNotAsk() {
        FakeSession session = new FakeSession();
        session.carried = 2;
        session.start(program(request(false)));
        assertEquals(List.of("popup HAS_ITEMS 2", "dialog ok"), session.log);
        assertEquals(2, session.carried);
    }

    @Test
    void waitingHidesTheDialogForItsTicks() {
        FakeSession session = new FakeSession().start(program(new Wait(null, 3, Wait.Unit.TICKS, false), say("later")));
        session.run.tick();
        session.run.tick();
        assertEquals(List.of("hide"), session.log);
        session.run.tick();
        assertEquals(List.of("hide", "dialog later"), session.log);
    }

    // every block, as the palette makes it, gives a module the host accepts
    @Test
    void everyBlockCompilesAndLinks() {
        ItemSpec item = new ItemSpec("minecraft:stone", 1, null);
        Trade trade = new Trade(null, List.of(new Trade.Offer("minecraft:emerald", 1, "", 1, "minecraft:bread", 2, 3)));
        new FakeSession().start(program(new End(null), trade,
                new Walk(null, 1, 2, 3, false, true),
                new Sound(null, "minecraft:block.note_block.bell", 1, 1, Sound.Target.PLAYER),
                new Particle(null, "minecraft:heart", 0, 2, 0, 5, 0.5, 0),
                new Command(null, List.of("say hi"), Command.RunAs.SERVER),
                new EditEquipment(null, new Equipment(), true),
                new EditData(null, EditData.Mode.MERGE, "{Silent:1b}", "", EditData.Operation.SET, 0),
                new DataCondition(null, DataCondition.Target.PLAYER, "Health", DataCondition.Check.EXISTS, ""),
                new ScoreboardModify(null, DataCondition.Target.PLAYER, "coins", ScoreboardModify.Operation.ADD, 1),
                new PlaceBlock(null, 0, 0, 0, item),
                new DestroyBlock(null, 0, 0, 0, DestroyBlock.Speed.SURVIVAL),
                new WorldInteraction(null, 0, 0, 0, WorldInteraction.Click.RIGHT)));
    }
}
