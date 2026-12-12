package net.to0pa.npc_assembler.api.function;

import net.to0pa.npc_assembler.api.block.BlockCompiler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.impl.host.game.AddonFunctions;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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

    private static final Set<ValueType<?>> BUILTIN_PARAMS = Set.of(ValueType.NUMBER, ValueType.TEXT,
            ValueType.BOOLEAN, ValueType.ITEM, ValueType.BLOCK, ValueType.ENTITY);

    private final ResourceLocation id;
    private final List<ValueType<?>> params;
    private final Body body;

    private final String description;

    private ProgramFunction(ResourceLocation id, String description, List<ValueType<?>> params, Body body) {
        this.id = id;
        this.description = description;
        this.params = params;
        this.body = body;
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(Objects.requireNonNull(id, "id"));
    }

    public ResourceLocation id() {
        return id;
    }

    public String description() {
        return description;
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

        private String description = "";

        private Builder(ResourceLocation id) {
            this.id = id;
        }

        /**
         * What the function does, for people writing programs in text.
         */
        public Builder description(String text) {
            this.description = Objects.requireNonNull(text, "text");
            return this;
        }

        /**
         * Adds a parameter: {@link ValueType#NUMBER}, {@link ValueType#TEXT}, {@link ValueType#BOOLEAN},
         * {@link ValueType#ITEM}, {@link ValueType#BLOCK}, {@link ValueType#ENTITY}, or a type of an addon (one
         * with a namespaced name).
         */
        public Builder param(ValueType<?> type) {
            if (!BUILTIN_PARAMS.contains(type) && type.name().indexOf(':') < 0) {
                throw new IllegalArgumentException("A function cannot take " + type);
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
            ProgramFunction function = new ProgramFunction(id, description, List.copyOf(params),
                    Objects.requireNonNull(body, "body"));
            AddonFunctions.register(function);
            return function;
        }
    }
}
