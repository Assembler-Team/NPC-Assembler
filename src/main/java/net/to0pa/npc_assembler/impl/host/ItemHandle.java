package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.impl.vm.HostObject;
import org.jetbrains.annotations.ApiStatus;

/**
 * An item and an amount, as programs hold it.
 */
@ApiStatus.Internal
public interface ItemHandle extends HostObject {
    String KIND = "npc:item";

    String id();

    int count();

    @Override
    default String kind() {
        return KIND;
    }
}
