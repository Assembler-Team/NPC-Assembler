package net.to0pa.npc_assembler.impl.vm;

import java.util.Arrays;
import java.util.List;

/**
 * The list value: immutable.
 */
public final class ValueList {
    private final Object[] items;
    private final int weight;

    private ValueList(Object[] items) {
        this.items = items;
        long total = items.length;
        for (Object item : items) {
            if (item instanceof ValueList list) {
                total += list.weight;
            }
        }
        this.weight = (int) Math.min(total, Integer.MAX_VALUE);
    }

    static ValueList wrap(Object[] items) {
        return new ValueList(items);
    }

    public static ValueList of(Object... items) {
        return new ValueList(items.clone());
    }

    public static ValueList copyOf(List<?> items) {
        return new ValueList(items.toArray());
    }

    public int size() {
        return items.length;
    }

    public Object get(int index) {
        return items[index];
    }

    /**
     * The number of elements, counting those of nested lists every time they appear. This is what
     * {@link Limits#maxListSize()} limits, so that walking a list is always cheap.
     */
    public int weight() {
        return weight;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof ValueList list) || list.items.length != items.length || list.weight != weight) {
            return false;
        }
        for (int i = 0; i < items.length; i++) {
            if (!Values.equal(items[i], list.items[i])) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = 1;
        for (Object item : items) {
            hash = 31 * hash + (item instanceof Number number ? Double.hashCode(number.doubleValue() + 0.0) : item == null ? 0 : item.hashCode());
        }
        return hash;
    }

    @Override
    public String toString() {
        return Arrays.toString(items);
    }
}
