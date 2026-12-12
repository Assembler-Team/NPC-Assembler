package net.to0pa.npc_assembler.impl.host;

import org.jetbrains.annotations.ApiStatus;

/**
 * What a suspended program waits for: the tokens of the built-in host functions, understood by {@link ProgramRun}.
 */
@ApiStatus.Internal
public sealed interface Suspension {
    /**
     * A dialog is shown.
     *
     * @param choices how many answers to pick from, or 0 when the player only reads it
     */
    record Dialog(int choices) implements Suspension {}

    record Delay(int ticks) implements Suspension {}
}
