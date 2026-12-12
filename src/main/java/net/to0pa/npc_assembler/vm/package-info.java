/**
 * The NPC bytecode VM (see {@code docs/BYTECODE.md}).
 * <p>
 * Nothing in this package or below may import Minecraft, a mod loader or the rest of the mod: everything the
 * game does is reached through {@link net.to0pa.npc_assembler.vm.host.HostFunction}s. It targets Java 17.
 */
@ApiStatus.Internal
package net.to0pa.npc_assembler.vm;

import org.jetbrains.annotations.ApiStatus;
