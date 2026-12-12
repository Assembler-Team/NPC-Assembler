package net.to0pa.npc_assembler.api.function;

import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * The arguments of a {@link ProgramFunction} call, numbered in the order the parameters were added.
 */
@ApiStatus.NonExtendable
public interface ProgramArguments {
    double number(int index);

    String text(int index);

    boolean flag(int index);

    /**
     * The item or block of an {@link ValueType#ITEM} or {@link ValueType#BLOCK} parameter, with its amount. Empty
     * when there is none, for example when the item is not known to this server.
     */
    ItemStack item(int index);

    /**
     * The entity of an {@link ValueType#ENTITY} parameter, or null when there is none.
     */
    @Nullable Entity entity(int index);

    /**
     * The value of a parameter of an addon's type, or null when there is none.
     */
    <T> @Nullable T value(int index, ValueType<T> type);
}
