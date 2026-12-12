package net.to0pa.npc_assembler.api.block;

import org.jetbrains.annotations.ApiStatus;

/**
 * A value a compiled block has while it runs, made by a {@link BlockCompiler}. It is only a handle: what it holds
 * is known when the program runs. Pass it back to the compiler that made it, within the same call.
 */
@ApiStatus.NonExtendable
public interface ProgramValue {}
