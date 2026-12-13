package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

/**
 * The real {@link ItemHandle}. Keeps its own copy, since an {@link ItemSpec} can be changed.
 */
@ApiStatus.Internal
public final class ItemObject implements ItemHandle {
    private final ItemSpec spec;

    public ItemObject(ItemSpec spec) {
        this.spec = spec.copy();
    }

    /**
     * A copy with another amount.
     */
    public ItemSpec spec(int count) {
        ItemSpec copy = spec.copy();
        copy.count = ItemSpec.clampCount(count);
        return copy;
    }

    @Override
    public String id() {
        return spec.id;
    }

    @Override
    public int count() {
        return spec.count;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ItemObject item && item.spec.count == spec.count && item.spec.id.equals(spec.id)
                && Objects.equals(item.spec.data, spec.data);
    }

    @Override
    public int hashCode() {
        return Objects.hash(spec.id, spec.count, spec.data);
    }

    @Override
    public String toString() {
        return spec.count + "x " + spec.id;
    }
}
