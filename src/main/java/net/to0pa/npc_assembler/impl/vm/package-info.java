/**
 * The NPC bytecode VM (see {@code docs/BYTECODE.md}).
 * <p>
 * Nothing in this package or below may import Minecraft, a mod loader or the rest of the mod: everything the
 * game does is reached through {@link net.to0pa.npc_assembler.impl.vm.host.HostFunction}s. It targets Java 17.
 * The one exception is the module format that addons see, in {@code api}: {@code BytecodeModule},
 * {@code HostConstant} and {@code ModuleException}, which follow the same rule.
 */
@ApiStatus.Internal
package net.to0pa.npc_assembler.impl.vm;

import org.jetbrains.annotations.ApiStatus;
