package net.to0pa.npc_assembler.impl.compiler;

import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.api.block.BlockCompiler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ProgramValue;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import com.macuguita.npcasm.BytecodeModule;
import net.to0pa.npc_assembler.api.function.FunctionResult;
import net.to0pa.npc_assembler.api.function.ProgramFunction;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.block.*;
import com.macuguita.npcasm.Op;
import com.macuguita.npcasm.Vm;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void eachTriggerBlockRunsItsOwnBlocks() {
        NpcProgram program = program(say("main"));
        Dialog target = say("jumped");
        program.loose.add(new NpcProgram.LooseStack(0, 0, new ArrayList<>(List.of(say("not run")))));
        program.loose.add(new NpcProgram.LooseStack(0, 0, new ArrayList<>(List.of(TriggerBlock.createDefault(), say("first")))));
        program.loose.add(new NpcProgram.LooseStack(0, 0, new ArrayList<>(List.of(TriggerBlock.createDefault(),
                new Goto(null, target.id)))));
        program.script.add(new End(null));
        program.script.add(target);
        assertEquals(List.of("dialog main"), new FakeSession().start(program).log);
        assertEquals(List.of("dialog first"), new FakeSession().start(program, ProgramCompiler.triggerEntry(0)).log);
        assertEquals(List.of("dialog jumped"), new FakeSession().start(program, ProgramCompiler.triggerEntry(1)).log);
    }

    private static Dialog say(String text, Dialog.Answer... answers) {
        return new Dialog(null, List.of(text), List.of(answers));
    }

    private static Dialog.Answer answer(String text, Program... body) {
        return new Dialog.Answer(text, ShortcutKey.NONE, List.of(body));
    }

    private static Program fill(Program block, ExternalSetting<?> setting, ValueBlock<?> value) {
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
    void andOrBlocks() {
        boolean[] flags = {false, true};
        for (boolean first : flags) {
            for (boolean second : flags) {
                assertEquals(first && second, runsYes(gate(LogicGateValue.and(null), new BooleanValue(null, first), new BooleanValue(null, second))));
                assertEquals(first || second, runsYes(gate(LogicGateValue.or(null), new BooleanValue(null, first), new BooleanValue(null, second))));
            }
        }
        // values only known when the program runs: an unset variable is empty (false), not of it is true
        for (boolean second : flags) {
            assertEquals(second, runsYes(gate(LogicGateValue.and(null), notUnset(), new BooleanValue(null, second))));
            assertEquals(true, runsYes(gate(LogicGateValue.or(null), notUnset(), new BooleanValue(null, second))));
            assertEquals(false, runsYes(gate(LogicGateValue.and(null), unset(), new BooleanValue(null, second))));
            assertEquals(second, runsYes(gate(LogicGateValue.or(null), unset(), new BooleanValue(null, second))));
            assertEquals(second, runsYes(gate(LogicGateValue.and(null), new BooleanValue(null, true), gate(LogicGateValue.or(null), unset(), new BooleanValue(null, second)))));
        }
        // empty holes count as false
        assertEquals(false, runsYes(LogicGateValue.and(null)));
        assertEquals(false, runsYes(LogicGateValue.or(null)));
        assertEquals(true, runsYes((ValueBlock<?>) fill(LogicGateValue.or(null), LogicGateValue.SECOND, new BooleanValue(null, true))));
    }

    @Test
    void mathBlock() {
        double[][] cases = {{9, 3}, {-4, 0}, {2.25, 1.5}};
        for (double[] c : cases) {
            assertMath(MathValue.Function.SQUARE_ROOT, c[0], c[1]);
        }
        assertMath(MathValue.Function.FLOOR, 2.7, 2);
        assertMath(MathValue.Function.FLOOR, -2.2, -3);
        assertMath(MathValue.Function.CEIL, 2.2, 3);
        assertMath(MathValue.Function.CEIL, -2.7, -2);
        assertMath(MathValue.Function.ROUND, 2.5, 3);
        assertMath(MathValue.Function.ROUND, -2.6, -3);
        assertMath(MathValue.Function.ABSOLUTE, -7.5, 7.5);
        assertMath(MathValue.Function.ABSOLUTE, 4, 4);
        // an empty hole counts as 0
        assertTrue(runsYes(equalTo(new MathValue(null, MathValue.Function.ABSOLUTE), 0)));
    }

    private static void assertMath(MathValue.Function function, double input, double expected) {
        // a constant in the hole is worked out when compiling
        MathValue constant = new MathValue(null, function);
        fill(constant, MathValue.INPUT, new NumberValue(null, input));
        assertTrue(runsYes(equalTo(constant, expected)), function + " " + input);
        // a number only known when the program runs: an unset variable (0) + input
        CalculationValue dynamic = new CalculationValue(null, CalculationValue.Operator.ADD);
        fill(dynamic, TwoNumberValue.FIRST, new GetVariable(null, "unset", ValueType.NUMBER));
        fill(dynamic, TwoNumberValue.SECOND, new NumberValue(null, input));
        MathValue running = new MathValue(null, function);
        fill(running, MathValue.INPUT, dynamic);
        assertTrue(runsYes(equalTo(running, expected)), function + " " + input + " (dynamic)");
    }

    private static CompareValue equalTo(ValueBlock<?> value, double expected) {
        CompareValue equal = new CompareValue(null, CompareValue.Comparison.EQUAL);
        fill(equal, TwoNumberValue.FIRST, value);
        fill(equal, TwoNumberValue.SECOND, new NumberValue(null, expected));
        return equal;
    }

    private static LogicGateValue gate(LogicGateValue gate, ValueBlock<?> first, ValueBlock<?> second) {
        fill(gate, LogicGateValue.FIRST, first);
        fill(gate, LogicGateValue.SECOND, second);
        return gate;
    }

    private static GetVariable unset() {
        return new GetVariable(null, "unset", ValueType.BOOLEAN);
    }

    private static NotValue notUnset() {
        NotValue not = new NotValue(null);
        fill(not, NotValue.INPUT, unset());
        return not;
    }

    private static boolean runsYes(ValueBlock<?> condition) {
        IfCondition check = new IfCondition(null, 1);
        fill(check, IfCondition.condition(0), condition);
        check.branches.get(0).add(say("yes"));
        check.branches.get(1).add(say("no"));
        return new FakeSession().start(program(check)).log.get(0).equals("dialog yes");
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

    @Test
    void chatVariablesCompileDirectlyToRegistersWithoutHostCalls() {
        SetVariable setScore = new SetVariable(null, "score", ValueType.NUMBER);
        fill(setScore, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 7));

        CalculationValue plusThree = new CalculationValue(null, CalculationValue.Operator.ADD);
        fill(plusThree, TwoNumberValue.FIRST, new GetVariable(null, "score", ValueType.NUMBER));
        fill(plusThree, TwoNumberValue.SECOND, new NumberValue(null, 3));
        SetVariable updateScore = new SetVariable(null, "score", ValueType.NUMBER);
        fill(updateScore, SetVariable.setting(ValueType.NUMBER), plusThree);

        ConvertTextValue asText = new ConvertTextValue(null);
        fill(asText, ConvertTextValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));

        NpcProgram compiled = program(setScore, updateScore, fill(say("own"), Dialog.pageSetting(0), asText));
        BytecodeModule module = ProgramCompiler.compile(compiled);
        // stored directly in a reserved register: zero session variable slots and zero var.* host calls
        assertEquals(0, module.variables());
        assertEquals(Set.of("npc_assembler:dialog.show", "npc_assembler:text.format"), importNames(module));
        assertEquals(List.of("dialog 10"), new FakeSession().start(compiled).log);
    }

    @Test
    void rememberedChatVariablesSurviveTheEndOfTheChat() {
        SetVariable setScore = new SetVariable(null, "score", ValueType.NUMBER);
        setScore.remember = true;
        fill(setScore, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 7));
        ConvertTextValue firstText = new ConvertTextValue(null);
        fill(firstText, ConvertTextValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));
        NpcProgram first = program(setScore, fill(say("own"), Dialog.pageSetting(0), firstText));

        // a later chat (another program of the same NPC): the variable starts with the remembered value
        CalculationValue plusThree = new CalculationValue(null, CalculationValue.Operator.ADD);
        fill(plusThree, TwoNumberValue.FIRST, new GetVariable(null, "score", ValueType.NUMBER));
        fill(plusThree, TwoNumberValue.SECOND, new NumberValue(null, 3));
        SetVariable updateScore = new SetVariable(null, "score", ValueType.NUMBER);
        updateScore.remember = true;
        fill(updateScore, SetVariable.setting(ValueType.NUMBER), plusThree);
        ConvertTextValue secondText = new ConvertTextValue(null);
        fill(secondText, ConvertTextValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));
        NpcProgram second = program(updateScore, fill(say("own"), Dialog.pageSetting(0), secondText));

        assertTrue(importNames(ProgramCompiler.compile(first)).contains("npc_assembler:var.remember"));
        FakeSession session = new FakeSession().start(first);
        session.start(second);
        assertEquals(List.of("dialog 7", "dialog 10"), session.log);
        assertEquals(10.0, session.memory.player(new java.util.UUID(0, 1), () -> {}).number("var:score"));
    }

    @Test
    void rememberedVariablesWithANameFromAHoleAreFoundInALaterChat() {
        NpcProgram first = program(rememberedByHole("gold", 42));
        GetVariable getGold = new GetVariable(null, "gold", ValueType.NUMBER);
        ConvertTextValue goldText = new ConvertTextValue(null);
        fill(goldText, ConvertTextValue.INPUT, getGold);
        NpcProgram second = program(rememberedByHole("silver", 1), fill(say("own"), Dialog.pageSetting(0), goldText));

        FakeSession session = new FakeSession().start(first);
        session.start(second);
        assertEquals(List.of("dialog 42"), session.log);
    }

    private static SetVariable rememberedByHole(String name, double value) {
        SetVariable set = new SetVariable(null, "", ValueType.ANY);
        set.remember = true;
        set.setExternal(SetVariable.NAME_SETTING.key(), true);
        MergeTextValue dynamicName = new MergeTextValue(null);
        fill(dynamicName, MergeTextValue.FIRST, new TextValue(null, name.substring(0, 2)));
        fill(dynamicName, MergeTextValue.SECOND, new TextValue(null, name.substring(2)));
        fill(set, SetVariable.NAME_SETTING, dynamicName);
        fill(set, SetVariable.setting(ValueType.ANY), new NumberValue(null, value));
        return set;
    }

    @Test
    void manyChatVariablesSpillCleanlyToSessionSlots() {
        List<Program> blocks = new ArrayList<>();
        for (int i = 0; i < 140; i++) {
            SetVariable set = new SetVariable(null, "v" + i, ValueType.NUMBER);
            fill(set, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, i));
            blocks.add(set);
        }
        ConvertTextValue last = new ConvertTextValue(null);
        fill(last, ConvertTextValue.INPUT, new GetVariable(null, "v139", ValueType.NUMBER));
        blocks.add(fill(say("own"), Dialog.pageSetting(0), last));

        NpcProgram compiled = program(blocks.toArray(Program[]::new));
        BytecodeModule module = ProgramCompiler.compile(compiled);
        assertEquals(12, module.variables());
        assertEquals(List.of("dialog 139"), new FakeSession().start(compiled).log);
    }

    @Test
    void dynamicChatVariablesUseReservedVarsMapWithoutHostCalls() {
        SetVariable setStatic = new SetVariable(null, "gold", ValueType.NUMBER);
        fill(setStatic, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 15));

        SetVariable setDynamic = new SetVariable(null, "", ValueType.ANY);
        setDynamic.setExternal(SetVariable.NAME_SETTING.key(), true);
        MergeTextValue dynamicName = new MergeTextValue(null);
        fill(dynamicName, MergeTextValue.FIRST, new TextValue(null, "go"));
        fill(dynamicName, MergeTextValue.SECOND, new TextValue(null, "ld"));
        fill(setDynamic, SetVariable.NAME_SETTING, dynamicName);
        fill(setDynamic, SetVariable.setting(ValueType.ANY), new NumberValue(null, 42));

        GetVariable getDynamic = new GetVariable(null, "", ValueType.ANY);
        getDynamic.setExternal(SetVariable.NAME_SETTING.key(), true);
        getDynamic.returns = GetVariable.Returns.NUMBER;
        fill(getDynamic, SetVariable.NAME_SETTING, new TextValue(null, "gold"));

        // wrong-type read falls back to own value instead of crashing
        GetVariable wrongType = new GetVariable(null, "", ValueType.ANY);
        wrongType.setExternal(SetVariable.NAME_SETTING.key(), true);
        wrongType.returns = GetVariable.Returns.TEXT;
        fill(wrongType, SetVariable.NAME_SETTING, new TextValue(null, "gold"));

        ConvertTextValue numText = new ConvertTextValue(null);
        fill(numText, ConvertTextValue.INPUT, getDynamic);

        NpcProgram mixed = program(setStatic, setDynamic,
                fill(say("own"), Dialog.pageSetting(0), numText),
                fill(say("fallback"), Dialog.pageSetting(0), wrongType));
        BytecodeModule module = ProgramCompiler.compile(mixed);
        assertEquals(0, module.variables());
        assertEquals(Op.MAP, Op.of(module.functions().get(0).code()[0]));
        assertEquals(Set.of("npc_assembler:dialog.show", "npc_assembler:text.format"), importNames(module));

        FakeSession session = new FakeSession().start(mixed);
        assertEquals("dialog 42 more", session.log.get(0));
        session.answer(0);
        assertEquals("dialog fallback", session.log.get(1));
    }

    @Test
    void isEmptyChecksNilWithoutHostCalls() {
        // unset variable -> true
        IsEmptyValue beforeSet = new IsEmptyValue(null);
        fill(beforeSet, IsEmptyValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));
        IfCondition checkBefore = new IfCondition(null, 1);
        fill(checkBefore, IfCondition.condition(0), beforeSet);
        checkBefore.branches.get(0).add(say("unset"));
        checkBefore.branches.get(1).add(say("set"));

        // set variable to 0 -> NOT empty (0 is a value, not nil)
        SetVariable setZero = new SetVariable(null, "score", ValueType.NUMBER);
        fill(setZero, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 0));
        IsEmptyValue afterZero = new IsEmptyValue(null);
        fill(afterZero, IsEmptyValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));
        IfCondition checkZero = new IfCondition(null, 1);
        fill(checkZero, IfCondition.condition(0), afterZero);
        checkZero.branches.get(0).add(say("zero empty"));
        checkZero.branches.get(1).add(say("zero present"));

        // empty the variable (SetVariable with empty hole) -> true again
        SetVariable clearScore = new SetVariable(null, "score", ValueType.NUMBER);
        IsEmptyValue afterClear = new IsEmptyValue(null);
        fill(afterClear, IsEmptyValue.INPUT, new GetVariable(null, "score", ValueType.NUMBER));
        IfCondition checkClear = new IfCondition(null, 1);
        fill(checkClear, IfCondition.condition(0), afterClear);
        checkClear.branches.get(0).add(say("cleared"));
        checkClear.branches.get(1).add(say("still set"));

        // empty hole -> true, literal -> false
        IfCondition checkEmptyHole = new IfCondition(null, 1);
        fill(checkEmptyHole, IfCondition.condition(0), new IsEmptyValue(null));
        checkEmptyHole.branches.get(0).add(say("hole empty"));

        NpcProgram compiled = program(checkBefore, setZero, checkZero, clearScore, checkClear, checkEmptyHole);
        BytecodeModule module = ProgramCompiler.compile(compiled);
        assertEquals(Set.of("npc_assembler:dialog.show"), importNames(module));

        FakeSession session = new FakeSession().start(compiled);
        assertEquals("dialog unset more", session.log.get(0));
        session.answer(0);
        assertEquals("dialog zero present more", session.log.get(1));
        session.answer(0);
        assertEquals("dialog cleared more", session.log.get(2));
        session.answer(0);
        assertEquals("dialog hole empty", session.log.get(3));
    }

    @Test
    void dynamicMathAndComparisonsRunEntirelyInVm() {
        SetVariable setA = new SetVariable(null, "a", ValueType.NUMBER);
        fill(setA, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, -7.5));
        SetVariable setB = new SetVariable(null, "b", ValueType.NUMBER);
        fill(setB, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 2));
        SetVariable setZero = new SetVariable(null, "z", ValueType.NUMBER);
        fill(setZero, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 0));

        // dynamic remainder: -7.5 % 2 == -1.5 (sign of first operand)
        CalculationValue rem = new CalculationValue(null, CalculationValue.Operator.REMAINDER);
        fill(rem, TwoNumberValue.FIRST, new GetVariable(null, "a", ValueType.NUMBER));
        fill(rem, TwoNumberValue.SECOND, new GetVariable(null, "b", ValueType.NUMBER));

        // division by zero gives 0
        CalculationValue divZero = new CalculationValue(null, CalculationValue.Operator.DIVIDE);
        fill(divZero, TwoNumberValue.FIRST, new GetVariable(null, "a", ValueType.NUMBER));
        fill(divZero, TwoNumberValue.SECOND, new GetVariable(null, "z", ValueType.NUMBER));

        // power: 2 ^ 3 == 8
        CalculationValue pow = new CalculationValue(null, CalculationValue.Operator.POWER);
        fill(pow, TwoNumberValue.FIRST, new GetVariable(null, "b", ValueType.NUMBER));
        fill(pow, TwoNumberValue.SECOND, new NumberValue(null, 3));

        // epsilon equality: -1.5 = -1.5000000001 -> true
        CompareValue eq = new CompareValue(null, CompareValue.Comparison.EQUAL);
        fill(eq, TwoNumberValue.FIRST, rem);
        fill(eq, TwoNumberValue.SECOND, new NumberValue(null, -1.5000000001));

        // dynamic comparison: 0 < 8 -> true
        CompareValue less = new CompareValue(null, CompareValue.Comparison.LESS);
        fill(less, TwoNumberValue.FIRST, divZero);
        fill(less, TwoNumberValue.SECOND, pow);

        IfCondition checkEq = new IfCondition(null, 1);
        fill(checkEq, IfCondition.condition(0), eq);
        checkEq.branches.get(0).add(say("rem ok"));
        checkEq.branches.get(1).add(say("rem bad"));

        IfCondition checkLess = new IfCondition(null, 1);
        fill(checkLess, IfCondition.condition(0), less);
        checkLess.branches.get(0).add(say("less ok"));
        checkLess.branches.get(1).add(say("less bad"));

        NpcProgram compiled = program(setA, setB, setZero, checkEq, checkLess);
        BytecodeModule module = ProgramCompiler.compile(compiled);
        assertEquals(Set.of("npc_assembler:dialog.show"), importNames(module));
        // short conditional jumps use a single JMPIF/JMPNIF instruction
        boolean hasShortCondJump = Arrays.stream(module.functions().get(0).code())
                .mapToObj(Op::of)
                .anyMatch(op -> op == Op.JMPIF || op == Op.JMPNIF);
        assertTrue(hasShortCondJump);

        FakeSession session = new FakeSession().start(compiled);
        assertEquals("dialog rem ok more", session.log.get(0));
        session.answer(0);
        assertEquals("dialog less ok", session.log.get(1));
    }

    @Test
    void convertTextAndCompareTextAvoidHostCallsWhenPossible() {
        ConvertTextValue fromNumber = new ConvertTextValue(null);
        fill(fromNumber, ConvertTextValue.INPUT, new NumberValue(null, 12));
        ConvertTextValue fromItem = new ConvertTextValue(null);
        fill(fromItem, ConvertTextValue.INPUT, new ItemValue(null, new ItemSpec("minecraft:apple", 1, null)));

        CompareTextValue same = new CompareTextValue(null, CompareTextValue.Comparison.EQUAL);
        fill(same, CompareTextValue.FIRST, new TextValue(null, "[hello](red)"));
        fill(same, CompareTextValue.SECOND, new TextValue(null, "hello"));

        IfCondition check = new IfCondition(null, 1);
        fill(check, IfCondition.condition(0), same);
        check.branches.get(0).add(fill(say("own"), Dialog.pageSetting(0), fromNumber));
        check.branches.get(0).add(fill(say("own"), Dialog.pageSetting(0), fromItem));

        NpcProgram compiled = program(check);
        BytecodeModule module = ProgramCompiler.compile(compiled);
        assertEquals(Set.of("npc_assembler:dialog.show"), importNames(module));

        FakeSession session = new FakeSession().start(compiled);
        assertEquals("dialog 12 more", session.log.get(0));
        session.answer(0);
        assertEquals("dialog minecraft:apple", session.log.get(1));
    }

    @Test
    void dynamicWaitDurationAndUseLimitRunWithoutRemovedStdHelpers() {
        SetVariable setWait = new SetVariable(null, "t", ValueType.NUMBER);
        fill(setWait, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 2.6));
        Wait wait = new Wait(null, 0, Wait.Unit.TICKS, false);
        fill(wait, Wait.AMOUNT_SETTING, new GetVariable(null, "t", ValueType.NUMBER));

        SetVariable setMax = new SetVariable(null, "max", ValueType.NUMBER);
        fill(setMax, SetVariable.setting(ValueType.NUMBER), new NumberValue(null, 1));
        Reward reward = new Reward("dyn_reward", new ItemSpec("minecraft:emerald", 1, null),
                new UseLimit(0, UseLimit.Scope.PER_PLAYER));
        reward.setExternal(Reward.LIMIT_SETTING.key(), true);
        fill(reward, Reward.LIMIT_SETTING, new GetVariable(null, "max", ValueType.NUMBER));
        reward.branches.get(0).add(say("given"));
        reward.branches.get(1).add(say("claimed"));

        NpcProgram compiled = program(setWait, wait, setMax, reward);
        BytecodeModule module = ProgramCompiler.compile(compiled);
        Set<String> imports = importNames(module);
        assertFalse(imports.contains("std:duration"));
        assertFalse(imports.contains("std:limit_reached"));

        FakeSession session = new FakeSession().start(compiled);
        assertEquals(List.of("hide"), session.log);
        // 2.6 rounds to 3 ticks
        session.run.tick();
        session.run.tick();
        assertEquals(1, session.log.size());
        session.run.tick();
        assertEquals(List.of("hide", "give 1", "popup GIFT 1", "dialog given"), session.log);
    }

    @Test
    void conditionalJumpRelaxesWhenSkippingOver32kInstructions() {
        // An IfCondition whose true branch has > 32767 instructions forces JMPIF/JMPNIF relaxation
        IfCondition huge = new IfCondition(null, 1);
        SetVariable setFlag = new SetVariable(null, "flag", ValueType.BOOLEAN);
        fill(setFlag, SetVariable.setting(ValueType.BOOLEAN), new BooleanValue(null, false));
        fill(huge, IfCondition.condition(0), new GetVariable(null, "flag", ValueType.BOOLEAN));
        for (int i = 0; i < 6_000; i++) {
            huge.branches.get(0).add(say("line " + i));
        }
        huge.branches.get(1).add(say("else branch"));

        NpcProgram compiled = program(setFlag, huge, say("after"));
        BytecodeModule module = ProgramCompiler.compile(compiled);
        assertTrue(module.functions().get(0).code().length > Short.MAX_VALUE);

        FakeSession session = new FakeSession().start(compiled);
        assertEquals("dialog else branch more", session.log.get(0));
        session.answer(0);
        assertEquals("dialog after", session.log.get(1));
    }

    private static Set<String> importNames(BytecodeModule module) {
        return module.imports().stream().map(BytecodeModule.Import::name).collect(Collectors.toSet());
    }

    // every block, as the palette makes it, gives a module the host accepts
    @Test
    void everyBlockCompilesAndLinks() {
        ItemSpec item = new ItemSpec("minecraft:stone", 1, null);
        Trade trade = new Trade(null, List.of(new Trade.Offer("minecraft:emerald", 1, "", 1, "minecraft:bread", 2, 3)));
        IfCondition checkData = new IfCondition(null, 1);
        checkData.setInput(IfCondition.condition(0).key(),
                new DataValue(null, DataValue.Returns.LOGIC, DataCondition.Target.PLAYER, "Health", DataCondition.Check.EXISTS, ""));
        new FakeSession().start(program(new End(null), trade,
                new Walk(null, 1, 2, 3, false, true),
                new Sound(null, "minecraft:block.note_block.bell", 1, 1, Sound.Target.PLAYER),
                new Particle(null, "minecraft:heart", 0, 2, 0, 5, 0.5, 0),
                new Command(null, List.of("say hi"), Command.RunAs.SERVER),
                new EditEquipment(null, new Equipment(), true),
                new EditData(null, EditData.Mode.MERGE, "{Silent:1b}", "", EditData.Operation.SET, 0),
                checkData,
                new ScoreboardModify(null, DataCondition.Target.PLAYER, "coins", ScoreboardModify.Operation.ADD, 1),
                new PlaceBlock(null, 0, 0, 0, item),
                new DestroyBlock(null, 0, 0, 0, DestroyBlock.Speed.SURVIVAL),
                new WorldInteraction(null, 0, 0, 0, WorldInteraction.Click.RIGHT)));
    }

    @Test
    void addonRuntimeHostTypePassesThroughOptionalSettingHole() {
        record Creature(String name) {}

        ValueType<Creature> creatureType = new ValueType<>("test:creature");
        ExternalSetting<Creature> hole = new ExternalSetting<>("creature", "test.creature", creatureType);
        List<String> observed = new ArrayList<>();

        ProgramFunction makeCreature = ProgramFunction
                .builder(ResourceLocation.tryParse("npc_assembler:test_make_creature"))
                .description("Test helper that creates a runtime creature host value.")
                .param(ValueType.TEXT)
                .register((context, args) -> FunctionResult.value(creatureType, new Creature(args.text(0))));
        ProgramFunction inspectCreature = ProgramFunction
                .builder(ResourceLocation.tryParse("npc_assembler:test_inspect_creature"))
                .description("Test helper that records a runtime creature host value.")
                .param(creatureType)
                .register((context, args) -> {
                    Creature creature = args.value(0, creatureType);
                    observed.add(creature == null ? "none" : creature.name());
                    return FunctionResult.none();
                });

        ValueBlock<Creature> producer = new ValueBlock<>(null) {
            @Override
            public ValueType<Creature> valueType() {
                return creatureType;
            }

            @Override
            public ProgramValue compileValue(BlockCompiler compiler) {
                return compiler.call(makeCreature, compiler.text("pikachu"));
            }

            @Override
            public BlockKind kind() {
                return null;
            }

            @Override
            protected void write(ValueOutput output) {}

            @Override
            public ValueBlock<Creature> copy() {
                return this;
            }
        };

        Program filledConsumer = new Program(null) {
            @Override
            public List<ExternalSetting<?>> externalSettings() {
                return List.of(hole);
            }

            @Override
            public void compile(BlockCompiler compiler) {
                compiler.call(inspectCreature, compiler.setting(hole));
            }

            @Override
            public BlockKind kind() {
                return null;
            }

            @Override
            protected void write(ValueOutput output) {}

            @Override
            public Program copy() {
                return this;
            }
        };
        filledConsumer.setInput(hole.key(), producer);

        Program emptyConsumer = new Program(null) {
            @Override
            public List<ExternalSetting<?>> externalSettings() {
                return List.of(hole);
            }

            @Override
            public void compile(BlockCompiler compiler) {
                compiler.call(inspectCreature, compiler.setting(hole));
            }

            @Override
            public BlockKind kind() {
                return null;
            }

            @Override
            protected void write(ValueOutput output) {}

            @Override
            public Program copy() {
                return this;
            }
        };
        emptyConsumer.setExternal(hole.key(), true);

        new FakeSession().start(program(filledConsumer, emptyConsumer));

        assertEquals(List.of("pikachu", "none"), observed);
    }
}
