package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.block.CompareValue;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import com.macuguita.npcasm.Op;
import com.macuguita.npcasm.Values;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ObjIntConsumer;

/**
 * A value to compute: writes the code that puts it in a register.
 */
@ApiStatus.Internal
interface Expr {
    // numbers this close count as equal (matching CompareValue)
    double EPSILON = 1.0E-9;
    // the biggest number the editor works with, a world border away
    double MAX_NUMBER = 30_000_000;

    record Constant(@Nullable Object value) implements Expr {
        @Override
        public void into(Code code, int register) {
            code.load(register, value);
        }
    }

    record Register(int source) implements Expr {
        @Override
        public void into(Code code, int register) {
            if (register != source) {
                code.abc(Op.MOVE, register, source, 0);
            }
        }
    }

    record Variable(String staticName, Expr nameExpr, ValueType<?> expectedType) implements Expr {
        @Override
        public void into(Code code, int register) {
            OptionalInt varsMap = code.varsMapRegister();
            // a variable remembered after the chat is read from the NPC's memory of the player
            String known = varsMap.isPresent() ? staticString(nameExpr).orElse(null) : staticName;
            if (known != null && code.isRemembered(known)) {
                ofType(host("npc_assembler:var.recall", constant(known)), expectedType).into(code, register);
                return;
            }
            if (varsMap.isPresent()) {
                Expr lookup = (targetCode, targetReg) -> {
                    int key = targetCode.allocate();
                    nameExpr.into(targetCode, key);
                    targetCode.abc(Op.INDEX, targetReg, varsMap.getAsInt(), key);
                    if (targetCode.recallMissing()) {
                        // not set in this chat: maybe remembered by a Set block whose name came from a hole
                        int missing = targetCode.allocate();
                        targetCode.load(missing, null);
                        targetCode.abc(Op.EQ, missing, targetReg, missing);
                        Code.Label done = targetCode.label();
                        targetCode.jumpUnless(missing, done);
                        targetCode.release(missing);
                        host("npc_assembler:var.recall", register(key)).into(targetCode, targetReg);
                        targetCode.bind(done);
                    }
                    targetCode.release(key);
                };
                ofType(lookup, expectedType).into(code, register);
            } else {
                code.getVariable(register, staticName);
            }
        }
    }

    void into(Code code, int register);

    static Expr constant(@Nullable Object value) {
        return new Constant(value);
    }

    static Expr number(double value) {
        return constant(value);
    }

    static Expr integer(long value) {
        return constant(value);
    }

    static Optional<Double> staticNumber(Expr expr) {
        return expr instanceof Constant constant && constant.value() instanceof Number number
                ? Optional.of(number.doubleValue()) : Optional.empty();
    }

    static Optional<Long> staticInteger(Expr expr) {
        return expr instanceof Constant constant && constant.value() instanceof Long number
                ? Optional.of(number) : Optional.empty();
    }

    static Optional<Boolean> staticBoolean(Expr expr) {
        return expr instanceof Constant constant && constant.value() instanceof Boolean flag
                ? Optional.of(flag) : Optional.empty();
    }

    static Optional<String> staticString(Expr expr) {
        return expr instanceof Constant constant && constant.value() instanceof String text
                ? Optional.of(text) : Optional.empty();
    }

    static boolean isPlainText(Expr expr) {
        return staticString(expr).filter(text -> !text.contains("${")).isPresent();
    }

    static Expr register(int source) {
        return new Register(source);
    }

    static Expr variable(String staticName, Expr nameExpr, ValueType<?> expectedType) {
        return new Variable(staticName, nameExpr, expectedType);
    }

    private static OptionalInt directRegister(Code code, Expr expr) {
        if (expr instanceof Register register) {
            return OptionalInt.of(register.source());
        }
        if (expr instanceof Variable variable) {
            return code.variableRegister(variable.staticName());
        }
        return OptionalInt.empty();
    }

    static Expr global(String name) {
        return (code, register) -> code.global(register, name);
    }

    static Expr unary(Op op, Expr operand) {
        return (code, register) -> {
            OptionalInt direct = directRegister(code, operand);
            if (direct.isPresent()) {
                code.abc(op, register, direct.getAsInt(), 0);
                return;
            }
            operand.into(code, register);
            code.abc(op, register, register, 0);
        };
    }

    static Expr binary(Op op, Expr first, Expr second) {
        return (code, register) -> {
            OptionalInt leftDirect = directRegister(code, first);
            OptionalInt rightDirect = directRegister(code, second);
            int mark = code.allocate();
            code.release(mark);
            int left;
            if (leftDirect.isPresent()) {
                left = leftDirect.getAsInt();
            } else {
                left = code.allocate();
                first.into(code, left);
            }
            int right;
            if (rightDirect.isPresent()) {
                right = rightDirect.getAsInt();
            } else {
                right = code.allocate();
                second.into(code, right);
            }
            code.abc(op, register, left, right);
            code.release(mark);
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
     * Turns a non-nil primitive value (number, bool, string) into text inside the VM using {@code CONCAT}.
     */
    static Expr toText(Expr value) {
        if (value instanceof Constant constant) {
            Object raw = constant.value();
            if (raw == null) {
                return constant("");
            }
            if (raw instanceof String || raw instanceof Double || raw instanceof Long || raw instanceof Boolean) {
                return constant(Values.text(raw));
            }
        }
        return (code, register) -> {
            value.into(code, register);
            code.abc(Op.CONCAT, register, register, 1);
        };
    }

    /**
     * {@code value}, or {@code fallback} when that is nil.
     */
    static Expr orElse(Expr value, Expr fallback) {
        if (fallback instanceof Constant constant && constant.value() == null) {
            return value;
        }
        if (value instanceof Constant constant) {
            return constant.value() == null ? fallback : value;
        }
        return (code, register) -> {
            value.into(code, register);
            Code.Label present = code.label();
            int nil = code.allocate();
            code.load(nil, null);
            code.abc(Op.EQ, nil, register, nil);
            code.jumpUnless(nil, present);
            code.release(nil);
            fallback.into(code, register);
            code.bind(present);
        };
    }

    /**
     * {@code value} when its runtime VM type matches {@code expected}, else nil.
     */
    static Expr ofType(Expr value, ValueType<?> expected) {
        if (expected == ValueType.ANY) {
            return value;
        }
        return (code, register) -> {
            value.into(code, register);
            int kind = code.allocate();
            int check = code.allocate();
            code.abc(Op.TYPEOF, kind, register, 0);
            Code.Label ok = code.label();
            if (expected == ValueType.NUMBER) {
                code.load(check, "num");
                code.abc(Op.EQ, check, kind, check);
                code.jumpIf(check, ok);
                code.load(check, "int");
            } else {
                code.load(check, vmTypeName(expected));
            }
            code.abc(Op.EQ, check, kind, check);
            code.jumpIf(check, ok);
            code.load(register, null);
            code.bind(ok);
            code.release(kind);
        };
    }

    private static String vmTypeName(ValueType<?> type) {
        if (type == ValueType.BOOLEAN) {
            return "bool";
        }
        if (type == ValueType.TEXT || type == ValueType.BLOCK) {
            return "str";
        }
        if (type == ValueType.ITEM) {
            return ItemHandle.KIND;
        }
        if (type == ValueType.ENTITY) {
            return BuiltinHost.ENTITY;
        }
        return type.name();
    }

    /**
     * Clamps {@code value} to {@code [-MAX_NUMBER, MAX_NUMBER]}, turning NaN into 0.
     */
    static Expr clampNumber(Expr value) {
        return clampRange(value, -MAX_NUMBER, MAX_NUMBER, 0.0);
    }

    /**
     * Clamps {@code value} to {@code [min, max]}, turning NaN into {@code onNaN}.
     */
    static Expr clampRange(Expr value, double min, double max, double onNaN) {
        Optional<Double> constant = staticNumber(value);
        if (constant.isPresent()) {
            double number = constant.get();
            return number(Double.isNaN(number) ? onNaN : Math.max(min, Math.min(max, number)));
        }
        return (code, register) -> {
            value.into(code, register);
            Code.Label done = code.label();
            Code.Label finite = code.label();
            Code.Label notLow = code.label();
            int check = code.allocate();
            code.abc(Op.EQ, check, register, register);
            code.jumpIf(check, finite);
            code.load(register, onNaN);
            code.jump(done);
            code.bind(finite);
            code.load(check, min);
            code.abc(Op.LT, check, register, check);
            code.jumpUnless(check, notLow);
            code.load(register, min);
            code.jump(done);
            code.bind(notLow);
            code.load(check, max);
            code.abc(Op.LT, check, check, register);
            code.jumpUnless(check, done);
            code.load(register, max);
            code.bind(done);
            code.release(check);
        };
    }

    /**
     * Rounds a finite bounded number half-up (matching {@link Math#round(double)}) via {@code floor(x + 0.5)}.
     */
    static Expr roundBounded(Expr value) {
        return staticNumber(value)
                .map(constant -> integer(Math.round(constant)))
                .orElseGet(() -> binary(Op.IDIV, binary(Op.ADD, value, number(0.5)), number(1.0)));
    }

    /**
     * {@code first / second}, or {@code 0.0} when {@code second} is 0.
     */
    static Expr safeDivide(Expr first, Expr second) {
        Optional<Double> leftStatic = staticNumber(first);
        Optional<Double> rightStatic = staticNumber(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            double divisor = rightStatic.get();
            return number(divisor == 0 ? 0.0 : leftStatic.get() / divisor);
        }
        return (code, register) -> {
            int left = code.allocate();
            first.into(code, left);
            int right = code.allocate();
            second.into(code, right);
            int zero = code.allocate();
            code.load(zero, 0.0);
            code.abc(Op.EQ, zero, right, zero);
            Code.Label divide = code.label();
            Code.Label done = code.label();
            code.jumpUnless(zero, divide);
            code.load(register, 0.0);
            code.jump(done);
            code.bind(divide);
            code.abc(Op.DIV, register, left, right);
            code.bind(done);
            code.release(left);
        };
    }

    /**
     * Truncated remainder {@code first % second} (with the sign of {@code first}), or {@code 0.0} when {@code second} is 0.
     */
    static Expr safeRemainder(Expr first, Expr second) {
        Optional<Double> leftStatic = staticNumber(first);
        Optional<Double> rightStatic = staticNumber(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            double divisor = rightStatic.get();
            return number(divisor == 0 ? 0.0 : leftStatic.get() % divisor);
        }
        return (code, register) -> {
            int left = code.allocate();
            first.into(code, left);
            int right = code.allocate();
            second.into(code, right);
            int temp = code.allocate();
            code.load(temp, 0.0);
            code.abc(Op.EQ, temp, right, temp);
            Code.Label nonZero = code.label();
            Code.Label done = code.label();
            code.jumpUnless(temp, nonZero);
            code.load(register, 0.0);
            code.jump(done);
            code.bind(nonZero);
            // widen to Double so abs + MOD never overflow on integer bounds
            code.load(temp, 0.0);
            code.abc(Op.ADD, left, left, temp);
            code.abc(Op.ADD, right, right, temp);
            int negative = code.allocate();
            code.abc(Op.LT, negative, left, temp);
            Code.Label leftPos = code.label();
            code.jumpUnless(negative, leftPos);
            code.abc(Op.NEG, left, left, 0);
            code.bind(leftPos);
            code.abc(Op.LT, temp, right, temp);
            Code.Label rightPos = code.label();
            code.jumpUnless(temp, rightPos);
            code.abc(Op.NEG, right, right, 0);
            code.bind(rightPos);
            code.abc(Op.MOD, register, left, right);
            code.jumpUnless(negative, done);
            code.abc(Op.NEG, register, register, 0);
            code.bind(done);
            code.release(left);
        };
    }

    /**
     * {@code first and second} ({@code and}) or {@code first or second}, both Logic values. {@code second} is only
     * computed when {@code first} does not decide the result.
     */
    static Expr logicGate(boolean and, Expr first, Expr second) {
        Optional<Boolean> leftStatic = staticBoolean(first);
        if (leftStatic.isPresent()) {
            // and: false decides, true leaves the second; or: true decides, false leaves the second
            return leftStatic.get() == and ? second : constant(!and);
        }
        Optional<Boolean> rightStatic = staticBoolean(second);
        if (rightStatic.isPresent() && rightStatic.get() != and) {
            // and false / or true: the first is still computed (it may call the game) but does not matter
            return (code, register) -> {
                first.into(code, register);
                code.load(register, !and);
            };
        }
        return (code, register) -> {
            first.into(code, register);
            Code.Label done = code.label();
            if (and) {
                code.jumpUnless(register, done);
            } else {
                code.jumpIf(register, done);
            }
            second.into(code, register);
            code.bind(done);
        };
    }

    /**
     * Compares two numbers with tolerance {@link #EPSILON} inside the VM.
     */
    static Expr compareNumbers(CompareValue.Comparison comparison, Expr first, Expr second) {
        Optional<Double> leftStatic = staticNumber(first);
        Optional<Double> rightStatic = staticNumber(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            double left = leftStatic.get();
            double right = rightStatic.get();
            boolean equal = Math.abs(left - right) < EPSILON;
            boolean result = switch (comparison) {
                case EQUAL -> equal;
                case NOT_EQUAL -> !equal;
                case LESS -> left < right && !equal;
                case GREATER -> left > right && !equal;
                case LESS_OR_EQUAL -> left < right || equal;
                case GREATER_OR_EQUAL -> left > right || equal;
            };
            return constant(result);
        }
        return switch (comparison) {
            case LESS -> binary(Op.LE, binary(Op.SUB, first, second), number(-EPSILON));
            case GREATER -> binary(Op.LE, number(EPSILON), binary(Op.SUB, first, second));
            case LESS_OR_EQUAL -> binary(Op.LT, binary(Op.SUB, first, second), number(EPSILON));
            case GREATER_OR_EQUAL -> binary(Op.LT, number(-EPSILON), binary(Op.SUB, first, second));
            case EQUAL, NOT_EQUAL -> (code, register) -> {
                int diff = code.allocate();
                binary(Op.SUB, first, second).into(code, diff);
                int limit = code.allocate();
                code.load(limit, -EPSILON);
                code.abc(Op.LT, register, limit, diff);
                Code.Label done = code.label();
                code.jumpUnless(register, done);
                code.load(limit, EPSILON);
                code.abc(Op.LT, register, diff, limit);
                code.bind(done);
                if (comparison == CompareValue.Comparison.NOT_EQUAL) {
                    code.abc(Op.NOT, register, register, 0);
                }
                code.release(diff);
            };
        };
    }
}
