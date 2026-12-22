package net.to0pa.npc_assembler.impl.compiler;

import com.macuguita.npcasm.BytecodeModule;
import net.to0pa.npc_assembler.impl.network.Packets;
import com.macuguita.npcasm.Insn;
import com.macuguita.npcasm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.HashSet;

/**
 * Builds a module with one function, {@link #ENTRY}. Registers are handed out like a stack: take one, and
 * {@link #release} back to it when its value is no longer needed.
 */
@ApiStatus.Internal
public final class Code {
    static final String ENTRY = BytecodeModule.INTERACT;
    // chat variables live directly in reserved registers; any beyond this spill to GETV / SETV slots
    private static final int MAX_REGISTER_VARIABLES = 128;

    static final class Label {
        private int position = -1;
        private final List<Integer> jumps = new ArrayList<>();
        private final List<CondJump> condJumps = new ArrayList<>();
        private final List<Switch> switches = new ArrayList<>();
    }

    private record CondJump(int from, Op op, int register) {}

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
    // chat variables kept in reserved registers (0 .. reserved - 1), and any spilled to session variable slots
    private final Map<String, Integer> registerVariables = new HashMap<>();
    private final Map<String, Integer> variables = new HashMap<>();
    // reserved register holding the visual runtime's __vars map when dynamic chat variable names are used, or -1
    private int varsMapRegister = -1;
    // chat variables remembered after the chat ends: read and written in the NPC's memory of the player
    // (npc_assembler:var.recall / var.remember) instead of registers or session slots
    private final Set<String> remembered = new HashSet<>();
    // a remembering Set variable gets its name from a hole: a variable missing from __vars is looked up in memory
    private boolean recallMissing;
    private int top;
    private int registers;
    // the extra entry points (Trigger blocks), in order: each sets TRIGGER_VARIABLE to its index and calls the main one
    private final List<String> triggerEntries = new ArrayList<>();
    // the session variable slot the trigger index is kept in, or -1
    private int triggerSlot = -1;

    void remember(Set<String> names, boolean recallMissing) {
        remembered.addAll(names);
        this.recallMissing = recallMissing;
    }

    boolean isRemembered(String name) {
        return remembered.contains(name);
    }

    boolean recallMissing() {
        return recallMissing;
    }

    void reserveVariables(List<String> names) {
        for (String name : names) {
            if (registerVariables.size() >= MAX_REGISTER_VARIABLES) {
                break;
            }
            if (!registerVariables.containsKey(name) && !remembered.contains(name)) {
                registerVariables.put(name, allocate());
            }
        }
    }

    /**
     * Reserves one register initialized to an empty {@code ValueMap} ({@code __vars}) for scripts that read or
     * write chat variables by runtime-computed names.
     */
    void reserveVarsMap() {
        varsMapRegister = allocate();
        emit(Insn.abc(Op.MAP, varsMapRegister, varsMapRegister, 0));
    }

    OptionalInt varsMapRegister() {
        return varsMapRegister < 0 ? OptionalInt.empty() : OptionalInt.of(varsMapRegister);
    }

    OptionalInt variableRegister(String name) {
        Integer register = registerVariables.get(name);
        return register == null ? OptionalInt.empty() : OptionalInt.of(register);
    }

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
     * Reads the chat variable {@code name} (nil until set in this session) into {@code register}.
     */
    void getVariable(int register, String name) {
        Integer reserved = registerVariables.get(name);
        if (reserved != null) {
            if (register != reserved) {
                emit(Insn.abc(Op.MOVE, register, reserved, 0));
            }
            return;
        }
        emit(Insn.abx(Op.GETV, register, variable(name)));
    }

    void setVariable(String name, int register) {
        Integer reserved = registerVariables.get(name);
        if (reserved != null) {
            if (register != reserved) {
                emit(Insn.abc(Op.MOVE, reserved, register, 0));
            }
            return;
        }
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
        int pc = code.size();
        if (!marks.isEmpty()) {
            DebugMarks.Mark last = marks.get(marks.size() - 1);
            if (last.pc() == pc) {
                if (marks.size() >= 2 && marks.get(marks.size() - 2).block().equals(block)) {
                    marks.remove(marks.size() - 1);
                } else {
                    marks.set(marks.size() - 1, new DebugMarks.Mark(pc, block));
                }
                return;
            }
            if (last.block().equals(block)) {
                return;
            }
        }
        marks.add(new DebugMarks.Mark(pc, block));
    }

    Label label() {
        Label label = new Label();
        labels.add(label);
        return label;
    }

    static boolean isUnbound(Label label) {
        return label.position < 0;
    }

    void bind(Label label) {
        label.position = code.size();
    }

    // jumps are written with no offset and filled in by build()
    void jump(Label target) {
        target.jumps.add(code.size());
        emit(Insn.sj(Op.JMP, 0));
    }

    // starts as one conditional jump; build() expands any whose target is over 32767 instructions away
    void jumpIf(int register, Label target) {
        target.condJumps.add(new CondJump(code.size(), Op.JMPIF, register));
        emit(Insn.asbx(Op.JMPIF, register, 0));
    }

    void jumpUnless(int register, Label target) {
        target.condJumps.add(new CondJump(code.size(), Op.JMPNIF, register));
        emit(Insn.asbx(Op.JMPNIF, register, 0));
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

    /**
     * Adds an entry point that runs the main function with {@code index} in the slot {@link #readTrigger} reads.
     */
    void triggerEntry(String name, int index) {
        if (triggerEntries.size() != index) {
            throw new IllegalArgumentException("trigger entries must be added in order");
        }
        triggerEntries.add(name);
    }

    /**
     * Reads into {@code register} the index of the trigger the program was started by: nil for the main entry point.
     */
    void readTrigger(int register) {
        if (triggerSlot < 0) {
            triggerSlot = variables.size();
            // a name no chat variable can have
            variables.put("\0trigger", triggerSlot);
        }
        emit(Insn.abx(Op.GETV, register, triggerSlot));
    }

    void halt() {
        emit(Insn.abc(Op.HALT, 0, 0, 0));
    }

    private void emit(int word) {
        code.add(word);
    }

    // expands conditional jumps that cannot fit in 16-bit sBx into an inverted 1-word skip + 24-bit JMP
    private void relaxConditionalJumps() {
        while (true) {
            boolean[] expand = new boolean[code.size()];
            boolean anyOverflow = false;
            for (Label label : labels) {
                for (CondJump jump : label.condJumps) {
                    int offset = label.position - jump.from() - 1;
                    if (offset < Short.MIN_VALUE || offset > Short.MAX_VALUE) {
                        expand[jump.from()] = true;
                        anyOverflow = true;
                    }
                }
            }
            if (!anyOverflow) {
                return;
            }
            int oldSize = code.size();
            int[] newPos = new int[oldSize + 1];
            int shifted = 0;
            for (int i = 0; i < oldSize; i++) {
                newPos[i] = shifted;
                shifted += expand[i] ? 2 : 1;
            }
            newPos[oldSize] = shifted;
            List<Integer> expanded = new ArrayList<>(shifted);
            for (int i = 0; i < oldSize; i++) {
                if (expand[i]) {
                    int word = code.get(i);
                    Op inverted = Op.of(word) == Op.JMPIF ? Op.JMPNIF : Op.JMPIF;
                    expanded.add(Insn.asbx(inverted, Insn.a(word), 1));
                    expanded.add(Insn.sj(Op.JMP, 0));
                } else {
                    expanded.add(code.get(i));
                }
            }
            code.clear();
            code.addAll(expanded);
            for (Label label : labels) {
                if (label.position >= 0) {
                    label.position = newPos[label.position];
                }
                label.jumps.replaceAll(from -> newPos[from]);
                List<CondJump> remaining = new ArrayList<>(label.condJumps.size());
                for (CondJump jump : label.condJumps) {
                    if (expand[jump.from()]) {
                        label.jumps.add(newPos[jump.from()] + 1);
                    } else {
                        remaining.add(new CondJump(newPos[jump.from()], jump.op(), jump.register()));
                    }
                }
                label.condJumps.clear();
                label.condJumps.addAll(remaining);
                for (int i = 0; i < label.switches.size(); i++) {
                    Switch target = label.switches.get(i);
                    label.switches.set(i, new Switch(newPos[target.from()], target.table(), target.slot()));
                }
            }
            for (int i = 0; i < marks.size(); i++) {
                DebugMarks.Mark mark = marks.get(i);
                marks.set(i, new DebugMarks.Mark(newPos[mark.pc()], mark.block()));
            }
        }
    }

    BytecodeModule build() {
        for (Label label : labels) {
            if (label.jumps.isEmpty() && label.condJumps.isEmpty() && label.switches.isEmpty()) {
                continue;
            }
            if (label.position < 0) {
                throw new IllegalStateException("A jump has no target");
            }
        }
        relaxConditionalJumps();
        int[] words = code.stream().mapToInt(Integer::intValue).toArray();
        for (Label label : labels) {
            if (label.jumps.isEmpty() && label.condJumps.isEmpty() && label.switches.isEmpty()) {
                continue;
            }
            for (int from : label.jumps) {
                words[from] = Insn.sj(Op.JMP, label.position - from - 1);
            }
            for (CondJump jump : label.condJumps) {
                words[jump.from()] = Insn.asbx(jump.op(), jump.register(), label.position - jump.from() - 1);
            }
            for (Switch jump : label.switches) {
                jump.table()[jump.slot()] = label.position - jump.from() - 1;
            }
        }
        int[][] tables = jumpTables.stream().map(table -> Arrays.copyOf(table, table.length)).toArray(int[][]::new);
        BytecodeModule.Function main = new BytecodeModule.Function(ENTRY, Math.max(1, registers), 0, words, tables);
        List<BytecodeModule.Custom> sections = marks.isEmpty() ? List.of()
                : List.of(new BytecodeModule.Custom(DebugMarks.SECTION, Packets.compress(DebugMarks.save(marks))));
        List<BytecodeModule.Function> functions = new ArrayList<>(List.of(main));
        Map<String, Integer> entries = new LinkedHashMap<>();
        entries.put(ENTRY, 0);
        for (int i = 0; i < triggerEntries.size() && triggerSlot >= 0; i++) {
            // index -> r0, r0 -> trigger slot, call the main function, stop
            int[] stub = {
                    Insn.asbx(Op.LOADI, 0, i),
                    Insn.abx(Op.SETV, 0, triggerSlot),
                    Insn.abx(Op.CALL, 0, 0),
                    Insn.abc(Op.HALT, 0, 0, 0)
            };
            entries.put(triggerEntries.get(i), functions.size());
            functions.add(new BytecodeModule.Function(triggerEntries.get(i), 1, 0, stub, new int[0][]));
        }
        return new BytecodeModule(List.copyOf(imports.keySet()), List.copyOf(globals.keySet()),
                new ArrayList<>(constants), functions, entries, variables.size(), sections);
    }
}
