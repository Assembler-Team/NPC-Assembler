package net.to0pa.npc_assembler.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * The arguments of a {@link ProgramFunction} call, numbered in the order the parameters were added.
 */
@ApiStatus.NonExtendable
public interface ProgramArguments {
    double number(int index);

    String text(int index);

    boolean flag(int index);
}
