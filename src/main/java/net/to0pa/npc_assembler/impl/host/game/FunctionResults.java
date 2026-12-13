package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.api.function.FunctionResult;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/**
 * The kinds of {@link FunctionResult}.
 */
@ApiStatus.Internal
public final class FunctionResults {
    public static final FunctionResult NONE = new None();

    public enum Focus {
        FREE, HELD
    }

    public record None() implements FunctionResult {}

    public record Value(Object value) implements FunctionResult {}

    public record Waiting(BooleanSupplier done, Focus focus) implements FunctionResult {}

    public record Question(String question, List<String> answers,
                           IntFunction<FunctionResult> onAnswer) implements FunctionResult {}

    private FunctionResults() {}
}
