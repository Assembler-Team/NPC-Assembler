package net.to0pa.npc_assembler.api;

import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.impl.host.game.AddonFunctions;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Something an addon can do in an NPC program: the server code behind its blocks. A compiled program refers to it
 * by its id, so register it once during mod setup, like a {@link BlockKind}, and keep the id and parameters as
 * they are once programs use them.
 *
 * <pre>{@code
 * public static final ProgramFunction HEAL = ProgramFunction
 *         .builder(ResourceLocation.fromNamespaceAndPath("mymod", "heal"))
 *         .param(ValueType.NUMBER)
 *         .register((context, arguments) -> {
 *             context.player().heal((float) arguments.number(0));
 *             return FunctionResult.value(true);
 *         });
 * }</pre>
 * A block calls it from {@link Program#compile} with {@link BlockCompiler#call}. On a server without the addon the
 * call does nothing and gives no value. A function that throws is logged, gives no value, and the program goes on.
 */
public final class ProgramFunction {
    /**
     * The code of a function. It runs on the server thread.
     */
    @FunctionalInterface
    public interface Body {
        FunctionResult call(BlockContext context, ProgramArguments arguments);
    }

    private final ResourceLocation id;
    private final List<ValueType<?>> params;
    private final Body body;

    private ProgramFunction(ResourceLocation id, List<ValueType<?>> params, Body body) {
        this.id = id;
        this.params = params;
        this.body = body;
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(Objects.requireNonNull(id, "id"));
    }

    public ResourceLocation id() {
        return id;
    }

    public List<ValueType<?>> params() {
        return params;
    }

    public Body body() {
        return body;
    }

    public static final class Builder {
        private final ResourceLocation id;
        private final List<ValueType<?>> params = new ArrayList<>();

        private Builder(ResourceLocation id) {
            this.id = id;
        }

        /**
         * Adds a parameter: {@link ValueType#NUMBER}, {@link ValueType#TEXT} or {@link ValueType#BOOLEAN}.
         */
        public Builder param(ValueType<?> type) {
            if (type != ValueType.NUMBER && type != ValueType.TEXT && type != ValueType.BOOLEAN) {
                throw new IllegalArgumentException("A function takes numbers, texts and true/false, not " + type);
            }
            params.add(type);
            return this;
        }

        /**
         * Makes the function and registers it.
         *
         * @throws IllegalArgumentException when the id is taken
         */
        public ProgramFunction register(Body body) {
            ProgramFunction function = new ProgramFunction(id, List.copyOf(params), Objects.requireNonNull(body, "body"));
            AddonFunctions.register(function);
            return function;
        }
    }
}
