package net.to0pa.npc_assembler.api.function;

import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.impl.host.EntityObject;
import net.to0pa.npc_assembler.impl.host.game.AddonObject;
import net.to0pa.npc_assembler.impl.host.game.FunctionResults;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/**
 * What a {@link ProgramFunction} gives back: a value for the program to use, or something to wait for first.
 */
@ApiStatus.NonExtendable
public interface FunctionResult {
    /**
     * Nothing to give: the program goes on.
     */
    static FunctionResult none() {
        return FunctionResults.NONE;
    }

    static FunctionResult value(double number) {
        return new FunctionResults.Value(number);
    }

    static FunctionResult value(String text) {
        return new FunctionResults.Value(text);
    }

    static FunctionResult value(boolean flag) {
        return new FunctionResults.Value(flag);
    }

    /**
     * An item and its amount, as a {@link ValueType#ITEM} value block gives it: the built-in blocks take it too.
     * An empty stack is no value.
     */
    static FunctionResult value(ItemStack stack) {
        return new FunctionResults.Value(stack.copy());
    }

    static FunctionResult value(Entity entity) {
        return new FunctionResults.Value(new EntityObject(entity));
    }

    /**
     * A value of an addon's type, for a parameter of that type.
     */
    static <T> FunctionResult value(ValueType<T> type, T value) {
        return new FunctionResults.Value(new AddonObject(type.name(), Objects.requireNonNull(value, "value")));
    }

    /**
     * Hides the dialog box and lets the player move until {@code done} returns true (checked once per tick).
     */
    static FunctionResult waitUntil(BooleanSupplier done) {
        return new FunctionResults.Waiting(done, FunctionResults.Focus.FREE);
    }

    /**
     * Like {@link #waitUntil}, but the player stays in the dialog, as in a cinematic.
     */
    static FunctionResult holdUntil(BooleanSupplier done) {
        return new FunctionResults.Waiting(done, FunctionResults.Focus.HELD);
    }

    /**
     * Shows {@code question} in the dialog box with {@code answers} to pick from. {@code onAnswer} gets the index
     * of the one picked and returns the result. Texts are shown as they are ({@link BlockContext#fillText}).
     */
    static FunctionResult ask(String question, List<String> answers, IntFunction<FunctionResult> onAnswer) {
        return new FunctionResults.Question(question, List.copyOf(answers), onAnswer);
    }
}
