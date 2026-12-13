package net.to0pa.npc_assembler.impl.host.game;

import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.impl.host.EntityObject;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.vm.VmFault;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
import java.util.Optional;

/**
 * What the game functions share.
 */
@ApiStatus.Internal
final class Functions {
    static final Type ENTITY = Type.obj(BuiltinHost.ENTITY).orNil();
    static final Type ITEM = Type.obj(ItemHandle.KIND);

    private Functions() {}

    static HostFunction.Builder<MinecraftHostContext> function(String name, Effect effect) {
        return HostFunction.<MinecraftHostContext>builder("npc_assembler:" + name, 1).effect(effect);
    }

    // of an argument that may be nil
    static Optional<Entity> entity(@Nullable Object value) {
        return Optional.ofNullable((EntityObject) value).map(EntityObject::entity);
    }

    static Optional<ItemSpec> item(@Nullable Object value) {
        return Optional.ofNullable((ItemObject) value).map(item -> item.spec(item.count()));
    }

    /**
     * The constant of {@code values} saved under {@code name}.
     */
    static <E extends Enum<E>> E named(E[] values, String name) {
        for (E value : values) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        throw new VmFault("unknown " + values[0].getDeclaringClass().getSimpleName() + " " + name);
    }
}
