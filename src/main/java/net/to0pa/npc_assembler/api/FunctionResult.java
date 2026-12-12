package net.to0pa.npc_assembler.api;

import net.to0pa.npc_assembler.impl.host.game.FunctionResults;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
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
