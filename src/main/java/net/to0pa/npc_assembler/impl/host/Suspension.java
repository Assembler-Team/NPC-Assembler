package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/**
 * What a suspended program waits for: the tokens of the built-in host functions, understood by {@link ProgramRun}.
 */
@ApiStatus.Internal
public sealed interface Suspension {
    /**
     * A dialog is shown.
     *
     * @param choices how many answers to pick from, or 0 when the player only reads it
     * @param then    decides what the host call gives for the picked answer, or null to give the answer itself
     */
    record Dialog(int choices, @Nullable IntFunction<HostResult> then) implements Suspension {
        public Dialog(int choices) {
            this(choices, null);
        }
    }

    record Delay(int ticks) implements Suspension {}

    /**
     * Waits for something in the game, checked every tick.
     */
    record Until(BooleanSupplier done) implements Suspension {}
}
