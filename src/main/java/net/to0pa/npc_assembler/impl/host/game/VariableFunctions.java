package net.to0pa.npc_assembler.impl.host.game;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.variable.GlobalVariables;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Map;

// Set / Get variable blocks whose name comes from a hole. A name written in the blocks is a VM session variable
// (GETV / SETV); the compiler checks a name from a hole against those first, and only a name no block writes goes
// to these functions, which keep it in the chat session (MinecraftHostContext.variables).
// Global variables (Set / Get global variable) are in the world's command storage, see GlobalVariables.
@ApiStatus.Internal
public final class VariableFunctions {
    // like the VM's default limit of session variables
    static final int MAX_VARIABLES = 256;
    // how many global variables the blocks create (commands and mods can add more)
    static final int MAX_GLOBALS = 4096;
    static final int MAX_GLOBAL_NAME_LENGTH = 64;

    private VariableFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        registry.register(Functions.function("var.get", Effect.READ)
                .description("The value of a variable of this chat session, by name; nil when it was not set.")
                .param("name", Type.STR.orNil()).returns(Type.ANY)
                .impl((context, args) -> HostResult.value(args[0] == null ? null : context.variables().get((String) args[0]))));
        registry.register(Functions.function("var.set", Effect.WRITE)
                .description("Sets a variable of this chat session, by name (nil empties it).")
                .param("name", Type.STR.orNil()).param("value", Type.ANY)
                .impl((context, args) -> {
                    if (args[0] != null) {
                        Map<String, Object> variables = context.variables();
                        String name = (String) args[0];
                        if (args[1] == null) {
                            variables.remove(name);
                        } else if (variables.containsKey(name) || variables.size() < MAX_VARIABLES) {
                            variables.put(name, args[1]);
                        }
                    }
                    return HostResult.nil();
                }));
        registry.register(Functions.function("global.get", Effect.READ)
                .description("The value of a global variable (command storage npc_assembler:globals), by name; nil when not set.")
                .param("name", Type.STR.orNil()).returns(Type.ANY)
                .impl((context, args) -> {
                    if (args[0] == null) {
                        return HostResult.nil();
                    }
                    MinecraftServer server = context.blockContext().server();
                    return HostResult.value(GlobalVariables.get(server, (String) args[0]).map(VariableFunctions::fromTag).orElse(null));
                }));
        registry.register(Functions.function("global.set", Effect.WRITE)
                .description("Sets a global variable (command storage npc_assembler:globals), by name (nil empties it).")
                .param("name", Type.STR.orNil()).param("value", Type.ANY)
                .impl((context, args) -> {
                    String name = (String) args[0];
                    if (name == null || name.isEmpty() || name.length() > MAX_GLOBAL_NAME_LENGTH) {
                        return HostResult.nil();
                    }
                    MinecraftServer server = context.blockContext().server();
                    Tag tag = toTag(args[1]);
                    if (tag != null && GlobalVariables.get(server, name).isEmpty()
                            && GlobalVariables.all(server).size() >= MAX_GLOBALS) {
                        return HostResult.nil();
                    }
                    GlobalVariables.set(server, name, tag);
                    return HostResult.nil();
                }));
        registry.register(Functions.function("value.of_type", Effect.PURE)
                .description("The value when it is of the type (number, boolean, text, item, block), else nil.")
                .param("value", Type.ANY).param("type", Type.STR).returns(Type.ANY)
                .impl((context, args) -> HostResult.value(ofType(args[0], (String) args[1]))));
    }

    private static @Nullable Object ofType(@Nullable Object value, String type) {
        boolean fits = switch (type) {
            case "number" -> value instanceof Number;
            case "boolean" -> value instanceof Boolean;
            // a block is its id
            case "text", "block" -> value instanceof String;
            case "item" -> value instanceof ItemHandle;
            // ticks, a whole number
            case "time_unit" -> value instanceof Long || value instanceof Integer;
            default -> false;
        };
        return fits ? value : null;
    }

    // a value of a program as stored in a global variable, null for none (nil, or a value that cannot be stored)
    private static @Nullable Tag toTag(@Nullable Object value) {
        if (value instanceof Boolean flag) {
            return ByteTag.valueOf(flag);
        }
        if (value instanceof Long || value instanceof Integer) {
            return IntTag.valueOf(((Number) value).intValue());
        }
        if (value instanceof Number number) {
            return DoubleTag.valueOf(number.doubleValue());
        }
        if (value instanceof String text) {
            return StringTag.valueOf(text);
        }
        if (value instanceof ItemHandle) {
            return Functions.item(value).flatMap(item -> encode(ItemSpec.CODEC, item)).orElse(null);
        }
        return null;
    }

    // a stored value as a value of a program, null when it is none of the types a program has
    private static @Nullable Object fromTag(Tag tag) {
        if (tag instanceof ByteTag flag) {
            return flag.getAsByte() != 0;
        }
        if (tag instanceof IntTag || tag instanceof net.minecraft.nbt.LongTag || tag instanceof net.minecraft.nbt.ShortTag) {
            return ((NumericTag) tag).getAsLong();
        }
        if (tag instanceof NumericTag number) {
            return number.getAsDouble();
        }
        if (tag instanceof StringTag text) {
            return text.getAsString();
        }
        if (tag instanceof CompoundTag) {
            return ItemSpec.CODEC.parse(NbtOps.INSTANCE, tag).result().map(ItemObject::new).orElse(null);
        }
        return null;
    }

    private static <T> java.util.Optional<Tag> encode(Codec<T> codec, T value) {
        return codec.encodeStart(NbtOps.INSTANCE, value).result();
    }
}
