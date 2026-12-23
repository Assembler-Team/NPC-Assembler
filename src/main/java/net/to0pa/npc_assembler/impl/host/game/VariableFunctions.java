package net.to0pa.npc_assembler.impl.host.game;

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
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.variable.GlobalVariables;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostRegistry;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.Type;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

// Global variables (Set / Get global variable) in the world's command storage, see GlobalVariables.
// Chat session variables live inside the VM itself (reserved registers, session slots, and the vars map), except
// the ones remembered after the chat (Set variable's "Remember after the chat"): those are in the NPC's memory of the
// player (NpcMemory, saved with the NPC), under "var:<name>" (number, text, true/false) or "var_item:<name>" (an item
// as SNBT text).
@ApiStatus.Internal
public final class VariableFunctions {
    // how many global variables the blocks create (commands and mods can add more)
    static final int MAX_GLOBALS = 4096;
    static final int MAX_GLOBAL_NAME_LENGTH = 64;

    static final String MEMORY_KEY = "var:";
    static final String MEMORY_ITEM_KEY = "var_item:";

    private VariableFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        registry.register(Functions.function("var.recall", Effect.READ)
                .description("A chat variable remembered after the chat, from what the NPC remembers about this player; nil when none.")
                .param("name", Type.STR.orNil()).returns(Type.ANY)
                .impl((context, args) -> args.optionalString(0)
                        .flatMap(name -> recall(context.playerMemory(), name))
                        .map(HostResult::value)
                        .orElseGet(HostResult::nil)));
        registry.register(Functions.function("var.remember", Effect.WRITE)
                .description("Keeps a chat variable after the chat, in what the NPC remembers about this player (nil forgets it).")
                .param("name", Type.STR.orNil()).param("value", Type.ANY)
                .impl((context, args) -> {
                    args.optionalString(0).filter(name -> !name.isEmpty())
                            .ifPresent(name -> remember(context.playerMemory(), name, args.raw(1)));
                    return HostResult.nil();
                }));
        registry.register(Functions.function("global.get", Effect.READ)
                .description("The value of a global variable (command storage npc_assembler:globals), by name; nil when not set.")
                .param("name", Type.STR.orNil()).returns(Type.ANY)
                .impl((context, args) -> args.optionalString(0)
                        .flatMap(name -> GlobalVariables.get(context.blockContext().server(), name))
                        .flatMap(VariableFunctions::fromTag)
                        .map(HostResult::value)
                        .orElseGet(HostResult::nil)));
        registry.register(Functions.function("global.set", Effect.WRITE)
                .description("Sets a global variable (command storage npc_assembler:globals), by name (nil empties it).")
                .param("name", Type.STR.orNil()).param("value", Type.ANY)
                .impl((context, args) -> {
                    String name = args.optionalString(0).orElse("");
                    if (name.isEmpty() || name.length() > MAX_GLOBAL_NAME_LENGTH) {
                        return HostResult.nil();
                    }
                    MinecraftServer server = context.blockContext().server();
                    Optional<Tag> tag = toTag(args.raw(1));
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

    private static Optional<Object> recall(NpcMemory memory, String name) {
        String key = MEMORY_KEY + name;
        Double number = memory.number(key);
        if (number != null) {
            return Optional.of(number);
        }
        String text = memory.text(key);
        if (text != null) {
            return Optional.of(text);
        }
        Boolean flag = memory.flag(key);
        if (flag != null) {
            return Optional.of(flag);
        }
        String item = memory.text(MEMORY_ITEM_KEY + name);
        if (item == null) {
            return Optional.empty();
        }
        try {
            return ItemSpec.CODEC.parse(NbtOps.INSTANCE, TagParser.parseTag(item)).result().map(ItemObject::new);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    // a value that cannot be remembered (or too long, or one key too many for the memory) is dropped
    private static void remember(NpcMemory memory, String name, @Nullable Object value) {
        String key = MEMORY_KEY + name;
        String itemKey = MEMORY_ITEM_KEY + name;
        try {
            if (value instanceof Number number) {
                memory.forget(itemKey);
                memory.set(key, number.doubleValue());
            } else if (value instanceof String text) {
                memory.forget(itemKey);
                memory.set(key, text);
            } else if (value instanceof Boolean flag) {
                memory.forget(itemKey);
                memory.set(key, flag);
            } else if (value instanceof ItemHandle) {
                memory.forget(key);
                Optional<Tag> tag = Functions.item(value).flatMap(item -> ItemSpec.CODEC.encodeStart(NbtOps.INSTANCE, item).result());
                if (tag.isPresent()) {
                    memory.set(itemKey, tag.get().toString());
                } else {
                    memory.forget(itemKey);
                }
            } else {
                memory.forget(key);
                memory.forget(itemKey);
            }
        } catch (RuntimeException e) {
            // keeps the chat going: the variable is just not remembered
        }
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
            return Functions.item(value).flatMap(item -> ItemSpec.CODEC.encodeStart(NbtOps.INSTANCE, item).result());
        }
        return Optional.empty();
    }

    // a stored value as a value of a program, empty when it is none of the types a program has
    private static Optional<Object> fromTag(Tag tag) {
        if (tag instanceof ByteTag flag) {
            return Optional.of(NbtAccess.toLong(flag) != 0);
        }
        if (tag instanceof IntTag || tag instanceof LongTag || tag instanceof ShortTag) {
            return Optional.of(NbtAccess.toLong((NumericTag) tag));
        }
        if (tag instanceof NumericTag number) {
            return Optional.of(NbtAccess.toDouble(number));
        }
        if (tag instanceof StringTag text) {
            return Optional.of(NbtAccess.toText(text));
        }
        if (tag instanceof CompoundTag) {
            return ItemSpec.CODEC.parse(NbtOps.INSTANCE, tag).result().map(ItemObject::new);
        }
        return Optional.empty();
    }
}
