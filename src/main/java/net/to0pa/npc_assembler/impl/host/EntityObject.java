package net.to0pa.npc_assembler.impl.host;

import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.vm.HostObject;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record EntityObject(Entity entity) implements HostObject {
    @Override
    public String kind() {
        return BuiltinHost.ENTITY;
    }
}
