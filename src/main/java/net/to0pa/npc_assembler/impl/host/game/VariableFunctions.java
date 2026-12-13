package net.to0pa.npc_assembler.impl.host.game;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.ShortTag;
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

import java.util.Optional;

// Global variables (Set / Get global variable) in the world's command storage, see GlobalVariables.
// Chat session variables live inside the VM itself (reserved registers, session slots, and the vars map).
@ApiStatus.Internal
public final class VariableFunctions {
    // how many global variables the blocks create (commands and mods can add more)
    static final int MAX_GLOBALS = 4096;
    static final int MAX_GLOBAL_NAME_LENGTH = 64;

    private VariableFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        registry.register(Functions.function("global.get", Effect.READ)
                .description("The value of a global variable (command storage npc_assembler:globals), by name; nil when not set.")
                .param("name", Type.STR.orNil()).returns(Type.ANY)
                .impl((context, args) -> {
                    if (args[0] == null) {
                        return HostResult.nil();
                    }
                    MinecraftServer server = context.blockContext().server();
                    return GlobalVariables.get(server, (String) args[0])
                            .flatMap(VariableFunctions::fromTag)
                            .map(HostResult::value)
                            .orElseGet(HostResult::nil);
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
                    Optional<Tag> tag = toTag(args[1]);
                    if (tag.isPresent()) {
                        CompoundTag storage = server.getCommandStorage().get(GlobalVariables.STORAGE);
                        if (!storage.contains(name) && storage.size() >= MAX_GLOBALS) {
                            return HostResult.nil();
                        }
                    }
                    GlobalVariables.set(server, name, tag.orElse(null));
                    return HostResult.nil();
                }));
    }

    // a value of a program as stored in a global variable, empty for none (nil, or a value that cannot be stored)
    private static Optional<Tag> toTag(@Nullable Object value) {
        if (value instanceof Boolean flag) {
            return Optional.of(ByteTag.valueOf(flag));
        }
        if (value instanceof Long number) {
            return Optional.of(number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE
                    ? IntTag.valueOf(number.intValue()) : LongTag.valueOf(number));
        }
        if (value instanceof Number number) {
            return Optional.of(DoubleTag.valueOf(number.doubleValue()));
        }
        if (value instanceof String text) {
            return Optional.of(StringTag.valueOf(text));
        }
        if (value instanceof ItemHandle) {
            return Functions.item(value).flatMap(item -> encode(ItemSpec.CODEC, item));
        }
        return Optional.empty();
    }

    // a stored value as a value of a program, empty when it is none of the types a program has
    private static Optional<Object> fromTag(Tag tag) {
        if (tag instanceof ByteTag flag) {
            return Optional.of(flag.getAsByte() != 0);
        }
        if (tag instanceof IntTag || tag instanceof LongTag || tag instanceof ShortTag) {
            return Optional.of(((NumericTag) tag).getAsLong());
        }
        if (tag instanceof NumericTag number) {
            return Optional.of(number.getAsDouble());
        }
        if (tag instanceof StringTag text) {
            return Optional.of(text.getAsString());
        }
        if (tag instanceof CompoundTag) {
            return ItemSpec.CODEC.parse(NbtOps.INSTANCE, tag).result().map(ItemObject::new);
        }
        return Optional.empty();
    }

    private static <T> Optional<Tag> encode(Codec<T> codec, T value) {
        return codec.encodeStart(NbtOps.INSTANCE, value).result();
    }
}
