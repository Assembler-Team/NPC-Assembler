package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.impl.vm.HostObject;
import org.jetbrains.annotations.ApiStatus;

/**
 * A value of an addon's type, as a program holds it: the kind is the type's name.
 */
@ApiStatus.Internal
public record AddonObject(String kind, Object value) implements HostObject {}
