package net.to0pa.npc_assembler.impl.compiler;

import com.mojang.serialization.Codec;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockCompiler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.function.FunctionResult;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.function.ProgramFunction;
import net.to0pa.npc_assembler.api.block.ProgramValue;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.ShortcutKey;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.impl.vm.Vm;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// What an addon can do through the public API, as a small addon would.
class AddonApiTest {
    private static final ExternalSetting<Double> AMOUNT = new ExternalSetting<>("amount", "amount", ValueType.NUMBER);
    private static final List<String> CALLS = new ArrayList<>();
    private static boolean ready;

    private static ProgramFunction note;
    private static ProgramFunction twice;
    private static ProgramFunction choose;
    private static ProgramFunction later;
    private static ProgramFunction broken;
    private static ProgramFunction paint;
    private static ProgramFunction mix;

    private static final ValueType<String> COLOR = ValueType.saved("test:color", Codec.STRING);
    private static final ExternalSetting<String> SHADE = new ExternalSetting<>("shade", "shade", COLOR);

    @BeforeAll
    static void register() {
        note = ProgramFunction.builder(NpcAssembler.id("test_note")).param(ValueType.NUMBER)
                .register((context, arguments) -> {
                    CALLS.add("note " + arguments.number(0));
                    return FunctionResult.none();
                });
        twice = ProgramFunction.builder(NpcAssembler.id("test_twice")).param(ValueType.NUMBER)
                .register((context, arguments) -> FunctionResult.value(arguments.number(0) * 2));
        choose = ProgramFunction.builder(NpcAssembler.id("test_choose"))
                .register((context, arguments) -> FunctionResult.ask("which?", List.of("first", "second"),
                        picked -> FunctionResult.value((double) picked)));
        later = ProgramFunction.builder(NpcAssembler.id("test_later"))
                .register((context, arguments) -> FunctionResult.waitUntil(() -> ready));
        broken = ProgramFunction.builder(NpcAssembler.id("test_broken"))
                .register((context, arguments) -> {
                    throw new IllegalStateException("broken on purpose");
                });
        paint = ProgramFunction.builder(NpcAssembler.id("test_paint")).param(COLOR)
                .register((context, arguments) -> {
                    CALLS.add("paint " + arguments.value(0, COLOR));
                    return FunctionResult.none();
                });
        mix = ProgramFunction.builder(NpcAssembler.id("test_mix"))
                .register((context, arguments) -> FunctionResult.value(COLOR, "purple"));
    }

    // a block whose code is whatever the test says, with two outputs that each hold a dialog
    private static final class Scripted extends Program {
        private final Consumer<BlockCompiler> script;
        private final List<List<Program>> outputs = List.of(new ArrayList<>(), new ArrayList<>());

        private Scripted(Consumer<BlockCompiler> script) {
            super(null);
            this.script = script;
            outputs.get(0).add(says("first output"));
            outputs.get(1).add(says("second output"));
        }

        @Override
        public void compile(BlockCompiler compiler) {
            script.accept(compiler);
        }

        @Override
        public int branchCount() {
            return outputs.size();
        }

        @Override
        public List<Program> branch(int index) {
            return outputs.get(index);
        }

        @Override
        public BlockKind kind() {
            return null; // kinds cannot be made without the game, and only error messages name it
        }

        @Override
        protected void write(ValueOutput output) {}

        @Override
        public Program copy() {
            return this;
        }
    }

    private static final class Doubled extends ValueBlock<Double> {
        private Doubled() {
            super(null);
        }

        @Override
        public ValueType<Double> valueType() {
            return ValueType.NUMBER;
        }

        @Override
        public ProgramValue compileValue(BlockCompiler compiler) {
            return compiler.call(twice, compiler.number(21));
        }

        @Override
        public BlockKind kind() {
            return null; // kinds cannot be made without the game, and only error messages name it
        }

        @Override
        protected void write(ValueOutput output) {}

        @Override
        public ValueBlock<Double> copy() {
            return this;
        }
    }

    private static Dialog says(String text, Dialog.Answer... answers) {
        return new Dialog(null, List.of(text), List.of(answers));
    }

    private static FakeSession run(Program... blocks) {
        NpcProgram program = new NpcProgram();
        program.script.addAll(List.of(blocks));
        CALLS.clear();
        return new FakeSession().start(program);
    }

    @Test
    void aSettingReachesTheFunction() {
        run(new Scripted(compiler -> compiler.call(note, compiler.setting(AMOUNT, 5.0))));
        assertEquals(List.of("note 5.0"), CALLS);
    }

    @Test
    void aValueBlockInTheHoleIsUsedInstead() {
        Scripted block = new Scripted(compiler -> compiler.call(note, compiler.setting(AMOUNT, 5.0)));
        block.setInput(AMOUNT.key(), new Doubled());
        run(block);
        assertEquals(List.of("note 42.0"), CALLS);
    }

    @Test
    void theAnswerPicksTheOutput() {
        FakeSession session = run(new Scripted(compiler -> compiler.runOutput(compiler.call(choose))), says("after"));
        session.answer(1);
        assertEquals("dialog second output more", session.log.get(1));
        session.answer(0);
        assertEquals("dialog after", session.log.get(2));
    }

    @Test
    void noValueRunsNoOutput() {
        FakeSession session = run(new Scripted(compiler -> compiler.runOutput(compiler.call(note, compiler.number(1)))),
                says("after"));
        assertEquals(List.of("dialog after"), session.log);
    }

    @Test
    void whenTheConditionHoldsItCanJumpAway() {
        Dialog target = says("jumped", new Dialog.Answer("ok", ShortcutKey.NONE, List.of()));
        FakeSession session = run(new Scripted(compiler -> {
            compiler.when(compiler.flag(false), compiler::end);
            compiler.when(compiler.flag(true), () -> compiler.jumpTo(target.id));
        }), says("skipped"), target);
        assertEquals(List.of("dialog jumped [ok]"), session.log);
    }

    @Test
    void theProgramWaits() {
        ready = false;
        FakeSession session = run(new Scripted(compiler -> compiler.call(later)), says("after"));
        session.run.tick();
        assertEquals(List.of("hide"), session.log);
        ready = true;
        session.run.tick();
        assertEquals("dialog after", session.log.get(1));
    }

    @Test
    void aFailingFunctionDoesNotStopTheDialog() {
        FakeSession session = run(new Scripted(compiler -> compiler.call(broken)), says("after"));
        assertEquals(List.of("dialog after"), session.log);
    }

    @Test
    void aServerWithoutTheAddonSkipsTheCall() {
        NpcProgram program = new NpcProgram();
        program.script.add(new Scripted(compiler -> compiler.runOutput(compiler.call(choose))));
        FakeSession session = new FakeSession().start(ProgramCompiler.compile(program), BuiltinHost.registry(payload -> null));
        assertEquals(Vm.Status.DONE, session.status());
        assertEquals(List.of(), session.log);
    }

    @Test
    void aSavedValueOfAnAddonTypeReachesTheFunction() {
        run(new Scripted(compiler -> compiler.call(paint, compiler.setting(SHADE, "deep \"red\""))));
        assertEquals(List.of("paint deep \"red\""), CALLS);
    }

    @Test
    void functionsPassAddonValuesToEachOther() {
        run(new Scripted(compiler -> compiler.call(paint, compiler.call(mix))));
        assertEquals(List.of("paint purple"), CALLS);
    }

    @Test
    void mistakesAreReportedWhenCompiling() {
        assertThrows(IllegalArgumentException.class, () -> run(new Scripted(compiler -> compiler.call(note))));
        assertThrows(IllegalArgumentException.class, () -> run(new Scripted(compiler -> compiler.runOutput(2))));
        assertThrows(IllegalArgumentException.class,
                () -> ProgramFunction.builder(NpcAssembler.id("test_note")).register((context, arguments) -> null));
    }
}
