package net.to0pa.npc_assembler.impl.vm;

import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.LinkedModule;
import net.to0pa.npc_assembler.impl.vm.host.Type;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One running program. It is a coroutine: {@link #start} runs it until it ends or a host function suspends it,
 * {@link #resume} continues it. It pauses when its {@link TickBudget} is used up, and {@link #proceed} goes on.
 * Not thread safe.
 *
 * @param <C> what host functions get about this session
 */
public final class Vm<C> {
    public enum Status {
        READY, RUNNING, SUSPENDED, PAUSED, DONE, FAILED
    }

    private static final class Frame {
        final BytecodeModule.Function function;
        final Object[] registers;
        int pc;
        // where the pending CALL or HOST puts its result
        int result;

        Frame(BytecodeModule.Function function) {
            this.function = function;
            this.registers = new Object[function.registers()];
        }
    }

    private final LinkedModule<C> module;
    private final C context;
    private final TickBudget budget;
    private final Object[] variables;
    private final List<Frame> frames = new ArrayList<>();

    private Status status = Status.READY;
    private Object suspension;
    private Type resumeType;
    private VmError error;
    // what is left of this run; pausing does not give it back
    private int fuel;

    public Vm(LinkedModule<C> module, C context) {
        this(module, context, new TickBudget(Integer.MAX_VALUE));
    }

    public Vm(LinkedModule<C> module, C context, TickBudget budget) {
        this.module = module;
        this.context = context;
        this.budget = budget;
        this.variables = new Object[module.variables()];
    }

    public Status status() {
        return status;
    }

    /**
     * What the suspending host function handed out, while {@link Status#SUSPENDED}. The VM does not look into it.
     */
    public @Nullable Object suspension() {
        return suspension;
    }

    /**
     * Why the program {@link Status#FAILED}.
     */
    public @Nullable VmError error() {
        return error;
    }

    public Status start(String entry) {
        expect(Status.READY);
        BytecodeModule.Function function = module.entry(entry);
        if (function == null) {
            throw new IllegalArgumentException("No entry point " + entry);
        }
        frames.add(new Frame(function));
        fuel = module.limits().fuel();
        return run();
    }

    /**
     * Continues after a suspension: {@code value} is the result of the host call. A value of the wrong type fails
     * the program.
     */
    public Status resume(Object value) {
        expect(Status.SUSPENDED);
        suspension = null;
        Frame frame = frames.get(frames.size() - 1);
        try {
            frame.registers[frame.result] = resumeType.coerce(Values.validate(value, module.limits()));
        } catch (VmFault fault) {
            return fail("resume value: " + fault.getMessage(), frame, frame.pc - 1);
        }
        fuel = module.limits().fuel();
        return run();
    }

    /**
     * Goes on after a {@link Status#PAUSED pause}. It pauses again while the budget is still used up.
     */
    public Status proceed() {
        expect(Status.PAUSED);
        return run();
    }

    /**
     * Ends the program, for example when the player leaves. Also safe from inside a host function.
     */
    public void kill() {
        if (status != Status.FAILED) {
            status = Status.DONE;
            suspension = null;
        }
    }

    private void expect(Status expected) {
        if (status != expected) {
            throw new IllegalStateException("The program is " + status + ", not " + expected);
        }
    }

    private Status fail(String message, Frame frame, int pc) {
        status = Status.FAILED;
        suspension = null;
        error = new VmError(message, frame.function.name(), pc);
        return status;
    }

    private Status run() {
        status = Status.RUNNING;
        while (status == Status.RUNNING) {
            if (!budget.take()) {
                status = Status.PAUSED;
                break;
            }
            Frame frame = frames.get(frames.size() - 1);
            int pc = frame.pc++;
            try {
                if (fuel-- <= 0) {
                    throw new VmFault("ran too long without waiting");
                }
                step(frame, frame.function.code()[pc]);
            } catch (VmFault fault) {
                return fail(fault.getMessage(), frame, pc);
            } catch (RuntimeException e) {
                return fail("host function crashed: " + e, frame, pc);
            }
        }
        return status;
    }

    // the module is verified: every index and jump is in range
    private void step(Frame frame, int word) {
        Object[] registers = frame.registers;
        int a = Insn.a(word);
        int b = Insn.b(word);
        int c = Insn.c(word);
        int bx = Insn.bx(word);
        Op op = Op.of(word);
        switch (op) {
            case NOP -> {
            }
            case MOVE -> registers[a] = registers[b];
            case LOADK -> registers[a] = module.constant(bx);
            case LOADI -> registers[a] = (long) Insn.sbx(word);
            case LOADB -> registers[a] = b != 0;
            case LOADNIL -> {
                for (int i = a; i <= a + b; i++) {
                    registers[i] = null;
                }
            }
            case ADD, SUB, MUL, DIV, IDIV, MOD -> registers[a] = Values.arithmetic(op, registers[b], registers[c]);
            case NEG -> registers[a] = Values.negate(registers[b]);
            case NOT -> registers[a] = !Values.truthy(registers[b]);
            case EQ -> registers[a] = Values.equal(registers[b], registers[c]);
            case LT -> registers[a] = Values.less(registers[b], registers[c], false);
            case LE -> registers[a] = Values.less(registers[b], registers[c], true);
            case CONCAT -> registers[a] = concat(registers, b, c);
            case PACK -> {
                Object[] items = new Object[c];
                System.arraycopy(registers, b, items, 0, c);
                ValueList list = ValueList.wrap(items);
                Values.checkList(list, module.limits());
                registers[a] = list;
            }
            case INDEX -> {
                ValueList list = list(registers[b]);
                long index = Values.integer(registers[c]);
                registers[a] = index >= 0 && index < list.size() ? list.get((int) index) : null;
            }
            case LEN -> registers[a] = registers[b] instanceof String text
                    ? (long) text.codePointCount(0, text.length())
                    : (long) list(registers[b]).size();
            case JMP -> frame.pc += Insn.sj(word);
            case JMPIF -> {
                if (Values.truthy(registers[a])) {
                    frame.pc += Insn.sbx(word);
                }
            }
            case JMPNIF -> {
                if (!Values.truthy(registers[a])) {
                    frame.pc += Insn.sbx(word);
                }
            }
            case SWITCH -> {
                int[] table = frame.function.jumpTables()[bx];
                long index = Values.integer(registers[a]);
                if (index >= 0 && index < table.length) {
                    frame.pc += table[(int) index];
                }
            }
            case CALL -> call(frame, a, module.function(bx));
            case RET -> ret(b == 1 ? registers[a] : null);
            case HALT -> status = Status.DONE;
            case HOST -> host(frame, a, bx);
            case GETG -> registers[a] = global(bx);
            case GETV -> registers[a] = variables[bx];
            case SETV -> variables[bx] = registers[a];
        }
    }

    private static ValueList list(Object value) {
        if (value instanceof ValueList list) {
            return list;
        }
        throw new VmFault("expected a list, got " + Values.typeName(value));
    }

    private String concat(Object[] registers, int from, int count) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < from + count; i++) {
            text.append(Values.text(registers[i]));
            Values.checkString(text.length(), module.limits());
        }
        return text.toString();
    }

    private void call(Frame caller, int a, BytecodeModule.Function function) {
        if (frames.size() >= module.limits().maxDepth()) {
            throw new VmFault("too many nested calls");
        }
        Frame frame = new Frame(function);
        System.arraycopy(caller.registers, a + 1, frame.registers, 0, function.params());
        caller.result = a;
        frames.add(frame);
    }

    private void ret(Object value) {
        frames.remove(frames.size() - 1);
        if (frames.isEmpty()) {
            status = Status.DONE;
            return;
        }
        Frame caller = frames.get(frames.size() - 1);
        caller.registers[caller.result] = value;
    }

    private @Nullable Object global(int index) {
        LinkedModule.Global<C> global = module.global(index);
        if (global == null) {
            return null;
        }
        return global.type().coerce(Values.validate(global.value().apply(context), module.limits()));
    }

    private void host(Frame frame, int a, int index) {
        HostFunction<C> function = module.hostFunction(index);
        if (function == null) { // optional and missing
            frame.registers[a] = null;
            return;
        }
        Object[] args = new Object[module.argc(index)];
        System.arraycopy(frame.registers, a + 1, args, 0, args.length);
        HostResult result = function.call(context, args);
        if (status != Status.RUNNING) {
            return; // the call ended the program
        }
        if (result.suspends()) {
            status = Status.SUSPENDED;
            suspension = result.token();
            resumeType = function.returns();
            frame.result = a;
            return;
        }
        try {
            frame.registers[a] = function.returns().coerce(Values.validate(result.value(), module.limits()));
        } catch (VmFault fault) {
            throw new VmFault(function.name() + " returned a bad value: " + fault.getMessage());
        }
    }
}
