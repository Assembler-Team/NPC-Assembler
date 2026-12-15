package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.EntityObject;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.TagParser;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.CompoundTag;
import com.mojang.serialization.Codec;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.to0pa.npc_assembler.api.function.FunctionResult;
import net.to0pa.npc_assembler.api.function.ProgramArguments;
import net.to0pa.npc_assembler.api.function.ProgramFunction;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.block.ShortcutKey;
import net.to0pa.npc_assembler.impl.host.HostContext;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.Suspension;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostArgs;
import com.macuguita.npcasm.host.HostFunction;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.Type;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.Supplier;

/**
 * Makes the functions of addons callable by programs.
 */
@ApiStatus.Internal
public final class AddonFunctions {
    // a saved value is written as SNBT, which wants a compound
    private static final String VALUE_KEY = "value";

    private record Arguments(HostArgs values, BlockContext context) implements ProgramArguments {
        @Override
        public double number(int index) {
            return values.number(index);
        }

        @Override
        public String text(int index) {
            return values.string(index);
        }

        @Override
        public boolean flag(int index) {
            return values.bool(index);
        }

        @Override
        public ItemStack item(int index) {
            return values.raw(index) instanceof ItemObject held
                    ? held.spec(held.count()).stackWithCount(context.level().registryAccess()) : ItemStack.EMPTY;
        }

        @Override
        public @Nullable Entity entity(int index) {
            return values.raw(index) instanceof EntityObject held ? held.entity() : null;
        }

        @Override
        @SuppressWarnings("unchecked") // the host checked that the kind is the parameter's type
        public <T> @Nullable T value(int index, ValueType<T> type) {
            if (values.raw(index) instanceof AddonObject held && held.kind().equals(type.name())) {
                return (T) held.value();
            }
            return null;
        }
    }

    private AddonFunctions() {}

    public static <T> void register(ValueType<T> type) {
        Codec<T> codec = type.codec().orElseThrow();
        MinecraftHost.registry().constantType(type.name(), payload -> new AddonObject(type.name(), decode(codec, payload)));
    }

    public static <T> String encode(Codec<T> codec, T value) {
        CompoundTag tag = new CompoundTag();
        tag.put(VALUE_KEY, codec.encodeStart(NbtOps.INSTANCE, value).result()
                .orElseThrow(() -> new IllegalArgumentException("Could not save " + value)));
        return tag.toString();
    }

    private static <T> T decode(Codec<T> codec, String payload) {
        CompoundTag tag;
        try {
            tag = TagParser.parseTag(payload);
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        return codec.parse(NbtOps.INSTANCE, tag.get(VALUE_KEY)).result()
                .orElseThrow(() -> new IllegalArgumentException("Not a saved value: " + payload));
    }

    public static void register(ProgramFunction function) {
        HostFunction.Builder<MinecraftHostContext> builder = HostFunction
                .<MinecraftHostContext>builder(function.id().toString(), 1)
                .effect(Effect.WRITE)
                .description(function.description())
                .returns(Type.ANY);
        List<ValueType<?>> params = function.params();
        for (int i = 0; i < params.size(); i++) {
            builder.param("argument " + i, type(params.get(i)));
        }
        MinecraftHost.register(builder.impl((context, args) -> guarded(context, function,
                () -> function.body().call(context.blockContext(),
                        new Arguments(args, context.blockContext())))));
    }

    private static Type<?> type(ValueType<?> type) {
        if (type == ValueType.NUMBER) {
            return Type.NUM;
        }
        if (type == ValueType.TEXT) {
            return Type.STR;
        }
        if (type == ValueType.BOOLEAN) {
            return Type.BOOL;
        }
        if (type == ValueType.ITEM || type == ValueType.BLOCK) {
            return Type.obj(ItemHandle.KIND).orNil();
        }
        return Type.obj(type == ValueType.ENTITY ? BuiltinHost.ENTITY : type.name()).orNil();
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
            if (given.value() instanceof ItemStack stack) {
                if (stack.isEmpty()) {
                    return HostResult.nil();
                }
                return HostResult.value(new ItemObject(
                        ItemSpec.of(stack, context.blockContext().level().registryAccess())));
            }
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
