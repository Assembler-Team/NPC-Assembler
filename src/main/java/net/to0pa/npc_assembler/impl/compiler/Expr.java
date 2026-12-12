package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.impl.vm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.ObjIntConsumer;

/**
 * A value to compute: writes the code that puts it in a register.
 */
@ApiStatus.Internal
interface Expr {
    void into(Code code, int register);

    static Expr constant(@Nullable Object value) {
        return (code, register) -> code.load(register, value);
    }

    static Expr number(double value) {
        return constant(value);
    }

    static Expr integer(long value) {
        return constant(value);
    }

    static Expr register(int source) {
        return (code, register) -> code.abc(Op.MOVE, register, source, 0);
    }

    static Expr global(String name) {
        return (code, register) -> code.global(register, name);
    }

    static Expr unary(Op op, Expr operand) {
        return (code, register) -> {
            operand.into(code, register);
            code.abc(op, register, register, 0);
        };
    }

    static Expr binary(Op op, Expr first, Expr second) {
        return (code, register) -> {
            int left = code.allocate();
            first.into(code, left);
            int right = code.allocate();
            second.into(code, right);
            code.abc(op, register, left, right);
            code.release(left);
        };
    }

    static Expr host(String function, Expr... arguments) {
        return call((code, base) -> code.host(base, function, arguments.length), arguments);
    }

    static Expr optionalHost(String function, Expr... arguments) {
        return call((code, base) -> code.optionalHost(base, function, arguments.length), arguments);
    }

    private static Expr call(ObjIntConsumer<Code> instruction, Expr[] arguments) {
        return (code, register) -> {
            // a call needs its arguments right after its result
            int base = code.isLast(register) ? register : code.allocate();
            for (Expr argument : arguments) {
                argument.into(code, code.allocate());
            }
            instruction.accept(code, base);
            if (base == register) {
                code.release(base + 1);
            } else {
                code.abc(Op.MOVE, register, base, 0);
                code.release(base);
            }
        };
    }

    static Expr list(List<Expr> items) {
        return (code, register) -> {
            int first = code.allocate();
            code.release(first);
            for (Expr item : items) {
                item.into(code, code.allocate());
            }
            code.abc(Op.PACK, register, first, items.size());
            code.release(first);
        };
    }

    static Expr concat(Expr first, Expr second) {
        return (code, register) -> {
            int left = code.allocate();
            first.into(code, left);
            second.into(code, code.allocate());
            code.abc(Op.CONCAT, register, left, 2);
            code.release(left);
        };
    }

    /**
     * {@code value}, or {@code fallback} when that is nil.
     */
    static Expr orElse(Expr value, Expr fallback) {
        return (code, register) -> {
            value.into(code, register);
            Code.Label present = code.label();
            int nil = code.allocate();
            code.load(nil, null);
            code.abc(Op.EQ, nil, register, nil);
            code.jumpUnless(nil, present);
            fallback.into(code, register);
            code.release(nil);
            code.bind(present);
        };
    }
}
