package net.to0pa.npc_assembler.impl.vm;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The rules of the value types: {@code null} (nil), {@link Boolean}, {@link Long} (int), {@link Double} (num),
 * {@link String}, {@link ValueList} and {@link HostObject}.
 */
public final class Values {
    private Values() {}

    public static String typeName(Object value) {
        if (value == null) {
            return "nil";
        }
        if (value instanceof Boolean) {
            return "bool";
        }
        if (value instanceof Long) {
            return "int";
        }
        if (value instanceof Double) {
            return "num";
        }
        if (value instanceof String) {
            return "str";
        }
        if (value instanceof ValueList) {
            return "list";
        }
        if (value instanceof HostObject object) {
            return object.kind();
        }
        return "a Java " + value.getClass().getSimpleName() + ", which is not a value";
    }

    /**
     * Rejects what the host must not hand to a program: other Java types, and too long strings or lists.
     */
    public static @Nullable Object validate(Object value, Limits limits) {
        if (value == null || value instanceof Boolean || value instanceof Long || value instanceof Double
                || value instanceof HostObject) {
            return value;
        }
        if (value instanceof String text) {
            checkString(text.length(), limits);
            return value;
        }
        if (value instanceof ValueList list) {
            checkList(list, limits);
            for (int i = 0; i < list.size(); i++) {
                validate(list.get(i), limits);
            }
            return value;
        }
        throw new VmFault("got " + typeName(value));
    }

    static void checkString(long length, Limits limits) {
        if (length > limits.maxStringLength()) {
            throw new VmFault("text is longer than " + limits.maxStringLength());
        }
    }

    static void checkList(ValueList list, Limits limits) {
        if (list.weight() > limits.maxListSize()) {
            throw new VmFault("list is bigger than " + limits.maxListSize());
        }
    }

    /**
     * Only nil and false are falsy.
     */
    public static boolean truthy(Object value) {
        return value != null && !Boolean.FALSE.equals(value);
    }

    public static boolean equal(Object a, Object b) {
        if (a instanceof Long x && b instanceof Long y) {
            return x.longValue() == y.longValue();
        }
        if (a instanceof Number x && b instanceof Number y) {
            return x.doubleValue() == y.doubleValue();
        }
        return Objects.equals(a, b);
    }

    static boolean less(Object a, Object b, boolean orEqual) {
        if (a instanceof Long x && b instanceof Long y) {
            return orEqual ? x <= y : x < y;
        }
        if (a instanceof Number x && b instanceof Number y) {
            return orEqual ? x.doubleValue() <= y.doubleValue() : x.doubleValue() < y.doubleValue();
        }
        if (a instanceof String x && b instanceof String y) {
            return orEqual ? x.compareTo(y) <= 0 : x.compareTo(y) < 0;
        }
        throw new VmFault("cannot order " + typeName(a) + " and " + typeName(b));
    }

    static Object arithmetic(Op op, Object a, Object b) {
        if (a instanceof Long x && b instanceof Long y && op != Op.DIV) {
            long left = x;
            long right = y;
            if ((op == Op.IDIV || op == Op.MOD) && right == 0) {
                throw new VmFault("integer division by zero");
            }
            return switch (op) {
                case ADD -> left + right;
                case SUB -> left - right;
                case MUL -> left * right;
                case IDIV -> Math.floorDiv(left, right);
                case MOD -> Math.floorMod(left, right);
                default -> throw new IllegalStateException(op.name());
            };
        }
        if (a instanceof Number x && b instanceof Number y) {
            double left = x.doubleValue();
            double right = y.doubleValue();
            return switch (op) {
                case ADD -> left + right;
                case SUB -> left - right;
                case MUL -> left * right;
                case DIV -> left / right;
                case IDIV -> Math.floor(left / right);
                case MOD -> floorMod(left, right);
                default -> throw new IllegalStateException(op.name());
            };
        }
        throw new VmFault("cannot " + op + " " + typeName(a) + " and " + typeName(b));
    }

    // the sign of the divisor, like the integer version
    private static double floorMod(double left, double right) {
        double rest = left % right;
        return rest != 0 && (rest < 0) != (right < 0) ? rest + right : rest;
    }

    static Object negate(Object value) {
        if (value instanceof Long x) {
            return -x;
        }
        if (value instanceof Double x) {
            return -x;
        }
        throw new VmFault("cannot negate " + typeName(value));
    }

    /**
     * The text {@code CONCAT} makes of a value. A whole num has no {@code .0}.
     */
    public static String text(Object value) {
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof Double number) {
            double x = number;
            return x == Math.rint(x) && Math.abs(x) < 1e15 ? Long.toString((long) x) : Double.toString(x);
        }
        if (value instanceof Long || value instanceof Boolean) {
            return value.toString();
        }
        throw new VmFault("cannot turn " + typeName(value) + " into text");
    }

    /**
     * An int, or a num that is whole.
     */
    public static long integer(Object value) {
        if (value instanceof Long x) {
            return x;
        }
        if (value instanceof Double x && x == Math.rint(x) && Math.abs(x) < 0x1p63) {
            return x.longValue();
        }
        throw new VmFault("expected a whole number, got " + (value instanceof Double ? value.toString() : typeName(value)));
    }
}
