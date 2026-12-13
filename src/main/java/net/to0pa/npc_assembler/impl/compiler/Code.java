package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.impl.vm.Insn;
import net.to0pa.npc_assembler.impl.vm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a module with one function, {@link #ENTRY}. Registers are handed out like a stack: take one, and
 * {@link #release} back to it when its value is no longer needed.
 */
@ApiStatus.Internal
final class Code {
    static final String ENTRY = BytecodeModule.INTERACT;

    static final class Label {
        private int position = -1;
        private final List<Integer> jumps = new ArrayList<>();
        private final List<Switch> switches = new ArrayList<>();
    }

    // where one slot of a jump table points: relative to the instruction after the SWITCH at `from`
    private record Switch(int from, int[] table, int slot) {}

    private final List<Integer> code = new ArrayList<>();
    private final List<Object> constants = new ArrayList<>();
    private final Map<Object, Integer> constantIndices = new HashMap<>();
    private final Map<BytecodeModule.Import, Integer> imports = new LinkedHashMap<>();
    private final Map<BytecodeModule.Global, Integer> globals = new LinkedHashMap<>();
    private final List<int[]> jumpTables = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<DebugMarks.Mark> marks = new ArrayList<>();
    // session variable index by variable name (Set / Get variable blocks)
    private final Map<String, Integer> variables = new HashMap<>();
    private int top;
    private int registers;

    int allocate() {
        registers = Math.max(registers, top + 1);
        return top++;
    }

    /**
     * Frees {@code register} and every register taken after it.
     */
    void release(int register) {
        top = register;
    }

    boolean isLast(int register) {
        return register == top - 1;
    }

    int constant(Object value) {
        return constantIndices.computeIfAbsent(value, added -> {
            constants.add(added);
            return constants.size() - 1;
        });
    }

    void load(int register, @Nullable Object value) {
        if (value == null) {
            emit(Insn.abc(Op.LOADNIL, register, 0, 0));
        } else if (value instanceof Boolean flag) {
            emit(Insn.abc(Op.LOADB, register, flag ? 1 : 0, 0));
        } else if (value instanceof Long number && number >= Short.MIN_VALUE && number <= Short.MAX_VALUE) {
            emit(Insn.asbx(Op.LOADI, register, number.intValue()));
        } else {
            emit(Insn.abx(Op.LOADK, register, constant(value)));
        }
    }

    void abc(Op op, int a, int b, int c) {
        emit(Insn.abc(op, a, b, c));
    }

    void global(int register, String name) {
        BytecodeModule.Global global = new BytecodeModule.Global(name, false);
        emit(Insn.abx(Op.GETG, register, globals.computeIfAbsent(global, added -> globals.size())));
    }

    private int variable(String name) {
        return variables.computeIfAbsent(name, added -> variables.size());
    }

    /**
     * Gives {@code name} a session variable now (see {@link #variableNames}).
     */
    void declareVariable(String name) {
        variable(name);
    }

    /**
     * The names that have a session variable, in index order.
     */
    List<String> variableNames() {
        String[] names = new String[variables.size()];
        variables.forEach((name, index) -> names[index] = name);
        return List.of(names);
    }

    /**
     * Reads the session variable {@code name} (nil until it is set in this session) into {@code register}.
     */
    void getVariable(int register, String name) {
        emit(Insn.abx(Op.GETV, register, variable(name)));
    }

    void setVariable(String name, int register) {
        emit(Insn.abx(Op.SETV, register, variable(name)));
    }

    /**
     * Calls a host function: the arguments are in the registers after {@code base}, the result goes into it.
     */
    void host(int base, String name, int arguments) {
        call(base, new BytecodeModule.Import(name, 1, arguments, false));
    }

    /**
     * Like {@link #host}, but a host without the function gives nil instead of refusing the module.
     */
    void optionalHost(int base, String name, int arguments) {
        call(base, new BytecodeModule.Import(name, 1, arguments, true));
    }

    private void call(int base, BytecodeModule.Import wanted) {
        emit(Insn.abx(Op.HOST, base, imports.computeIfAbsent(wanted, added -> imports.size())));
    }

    /**
     * The code from here on belongs to {@code block}, or to none when it is empty.
     */
    void mark(List<Integer> block) {
        marks.add(new DebugMarks.Mark(code.size(), block));
    }

    Label label() {
        Label label = new Label();
        labels.add(label);
        return label;
    }

    static boolean isBound(Label label) {
        return label.position >= 0;
    }

    void bind(Label label) {
        label.position = code.size();
    }

    // jumps are written with no offset and filled in by build()
    void jump(Label target) {
        target.jumps.add(code.size());
        emit(Insn.sj(Op.JMP, 0));
    }

    // a conditional jump only reaches 32767 instructions, so it hops over a long jump instead
    void jumpIf(int register, Label target) {
        emit(Insn.asbx(Op.JMPNIF, register, 1));
        jump(target);
    }

    void jumpUnless(int register, Label target) {
        emit(Insn.asbx(Op.JMPIF, register, 1));
        jump(target);
    }

    /**
     * Jumps to {@code targets[register]}, or goes on when the value is outside the list.
     */
    void switchOn(int register, List<Label> targets) {
        int[] table = new int[targets.size()];
        for (int slot = 0; slot < table.length; slot++) {
            targets.get(slot).switches.add(new Switch(code.size(), table, slot));
        }
        emit(Insn.abx(Op.SWITCH, register, jumpTables.size()));
        jumpTables.add(table);
    }

    void halt() {
        emit(Insn.abc(Op.HALT, 0, 0, 0));
    }

    private void emit(int word) {
        code.add(word);
    }

    BytecodeModule build() {
        int[] words = code.stream().mapToInt(Integer::intValue).toArray();
        for (Label label : labels) {
            if (label.jumps.isEmpty() && label.switches.isEmpty()) {
                continue;
            }
            if (label.position < 0) {
                throw new IllegalStateException("A jump has no target");
            }
            for (int from : label.jumps) {
                int offset = label.position - from - 1;
                words[from] = Insn.sj(Op.JMP, offset);
            }
            for (Switch jump : label.switches) {
                jump.table()[jump.slot()] = label.position - jump.from() - 1;
            }
        }
        int[][] tables = jumpTables.stream().map(table -> Arrays.copyOf(table, table.length)).toArray(int[][]::new);
        BytecodeModule.Function main = new BytecodeModule.Function(ENTRY, Math.max(1, registers), 0, words, tables);
        List<BytecodeModule.Custom> sections = marks.isEmpty() ? List.of()
                : List.of(new BytecodeModule.Custom(DebugMarks.SECTION, Packets.compress(DebugMarks.save(marks))));
        return new BytecodeModule(List.copyOf(imports.keySet()), List.copyOf(globals.keySet()),
                new ArrayList<>(constants), List.of(main), Map.of(ENTRY, 0), variables.size(), sections);
    }
}
