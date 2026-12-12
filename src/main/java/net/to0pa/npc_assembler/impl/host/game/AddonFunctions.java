package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.FunctionResult;
import net.to0pa.npc_assembler.api.ProgramArguments;
import net.to0pa.npc_assembler.api.ProgramFunction;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.block.ShortcutKey;
import net.to0pa.npc_assembler.impl.host.HostContext;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.Suspension;
import net.to0pa.npc_assembler.vm.host.Effect;
import net.to0pa.npc_assembler.vm.host.HostFunction;
import net.to0pa.npc_assembler.vm.host.HostResult;
import net.to0pa.npc_assembler.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.Supplier;

/**
 * Makes the functions of addons callable by programs.
 */
@ApiStatus.Internal
public final class AddonFunctions {
    private record Arguments(Object[] values) implements ProgramArguments {
        @Override
        public double number(int index) {
            return (Double) values[index];
        }

        @Override
        public String text(int index) {
            return (String) values[index];
        }

        @Override
        public boolean flag(int index) {
            return (Boolean) values[index];
        }
    }

    private AddonFunctions() {}

    public static void register(ProgramFunction function) {
        HostFunction.Builder<MinecraftHostContext> builder = HostFunction
                .<MinecraftHostContext>builder(function.id().toString(), 1)
                .effect(Effect.WRITE)
                .returns(Type.ANY);
        List<ValueType<?>> params = function.params();
        for (int i = 0; i < params.size(); i++) {
            builder.param("argument " + i, type(params.get(i)));
        }
        MinecraftHost.register(builder.impl((context, args) -> guarded(context, function,
                () -> function.body().call(context.blockContext(), new Arguments(args)))));
    }

    private static Type type(ValueType<?> type) {
        if (type == ValueType.NUMBER) {
            return Type.NUM;
        }
        return type == ValueType.TEXT ? Type.STR : Type.BOOL;
    }

    // an addon that fails must not take the dialog with it
    private static HostResult guarded(MinecraftHostContext context, ProgramFunction function,
                                      Supplier<FunctionResult> code) {
        try {
            return handle(context, function, code.get());
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.error("NPC program function {} failed", function.id(), e);
            return HostResult.nil();
        }
    }

    private static HostResult handle(MinecraftHostContext context, ProgramFunction function, FunctionResult result) {
        if (result instanceof FunctionResults.Value given) {
            return HostResult.value(given.value());
        }
        if (result instanceof FunctionResults.Waiting waiting) {
            context.hideDialog(waiting.focus() == FunctionResults.Focus.HELD);
            return HostResult.suspend(new Suspension.Until(waiting.done()));
        }
        if (result instanceof FunctionResults.Question question) {
            List<HostContext.Answer> answers = question.answers().stream()
                    .map(answer -> new HostContext.Answer(answer, ShortcutKey.NONE.getSerializedName()))
                    .toList();
            context.showDialog(List.of(question.question()), answers, false);
            return HostResult.suspend(new Suspension.Dialog(answers.size(), picked -> guarded(context, function,
                    () -> question.onAnswer().apply(picked))));
        }
        return HostResult.nil();
    }
}
