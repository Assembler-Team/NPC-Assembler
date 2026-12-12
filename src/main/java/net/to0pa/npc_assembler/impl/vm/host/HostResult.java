package net.to0pa.npc_assembler.impl.vm.host;

import org.jspecify.annotations.Nullable;

/**
 * What a host call gives: a value right away, or a suspension until the host resumes the program.
 */
public final class HostResult {
    private static final HostResult NOTHING = new HostResult(false, null, null);

    private final boolean suspends;
    private final Object value;
    private final Object token;

    private HostResult(boolean suspends, Object value, Object token) {
        this.suspends = suspends;
        this.value = value;
        this.token = token;
    }

    public static HostResult nil() {
        return NOTHING;
    }

    public static HostResult value(Object value) {
        return new HostResult(false, value, null);
    }

    /**
     * Parks the program. {@code token} tells whoever drives it what it waits for.
     */
    public static HostResult suspend(Object token) {
        return new HostResult(true, null, token);
    }

    public boolean suspends() {
        return suspends;
    }

    public @Nullable Object value() {
        return value;
    }

    public @Nullable Object token() {
        return token;
    }
}
