package net.to0pa.npc_assembler.impl.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Narrators: dialogs that belong to no entity, started with {@code /npc_assembler narrator <id>}. They are saved with the world in
 * vanilla command storage ({@code npc_assembler:narrators}), one compound per narrator under its id, holding its program
 * ({@code npc}) and what it remembers ({@code memory}).
 */
@ApiStatus.Internal
public final class Narrators {
    public static final ResourceLocation STORAGE = NpcAssembler.id("narrators");
    public static final int MAX_ID_LENGTH = 32;
    public static final int MAX_WIRE_ID_LENGTH = MAX_ID_LENGTH * 2;
    public static final int MAX_NARRATORS = 256;
    public static final String MISSING_PROBLEM = "npc_assembler.narrators.missing";
    // one word, so the command takes it without quotes
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.-]{1," + MAX_ID_LENGTH + "}");
    private static final String PROGRAM_KEY = "npc";
    private static final String MEMORY_KEY = "memory";
    private static final Map<String, MemoryStore> MEMORY = new HashMap<>();

    private Narrators() {}

    public static boolean validId(String id) {
        return ID.matcher(id).matches();
    }

    public static List<String> ids(MinecraftServer server) {
        CompoundTag stored = storage(server);
        List<String> ids = new ArrayList<>();
        for (String key : NbtAccess.keys(stored)) {
            if (NbtAccess.hasCompound(stored, key)) {
                ids.add(key);
            }
        }
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        return ids;
    }

    public static boolean exists(MinecraftServer server, String id) {
        return NbtAccess.hasCompound(storage(server), id);
    }

    /**
     * Why the narrator cannot be created (a translation key), or empty once it is.
     */
    public static Optional<String> create(MinecraftServer server, String id) {
        if (!validId(id)) {
            return Optional.of("npc_assembler.narrators.invalid_id");
        }
        CompoundTag all = copyStorage(server);
        if (NbtAccess.hasCompound(all, id)) {
            return Optional.of("npc_assembler.narrators.exists");
        }
        if (all.size() >= MAX_NARRATORS) {
            return Optional.of("npc_assembler.narrators.too_many");
        }
        NpcProgram program = NpcProgram.createDefault();
        program.info.name = "";
        CompoundTag entry = new CompoundTag();
        entry.put(PROGRAM_KEY, CompiledNpc.compile(program).save());
        all.put(id, entry);
        MEMORY.remove(id);
        server.getCommandStorage().set(STORAGE, all);
        return Optional.empty();
    }

    /**
     * Why the narrator cannot get the new ID (a translation key), or empty once it has it. Its program and memory
     * move with it.
     */
    public static Optional<String> rename(MinecraftServer server, String id, String newId) {
        if (!validId(newId)) {
            return Optional.of("npc_assembler.narrators.invalid_id");
        }
        CompoundTag all = copyStorage(server);
        if (!NbtAccess.hasCompound(all, id)) {
            return Optional.of(MISSING_PROBLEM);
        }
        if (newId.equals(id)) {
            return Optional.empty();
        }
        if (NbtAccess.hasCompound(all, newId)) {
            return Optional.of("npc_assembler.narrators.exists");
        }
        all.put(newId, NbtAccess.compound(all, id));
        all.remove(id);
        MemoryStore memory = MEMORY.remove(id);
        if (memory != null) {
            MEMORY.put(newId, memory);
        }
        server.getCommandStorage().set(STORAGE, all);
        DialogManager.onNarratorRenamed(id, newId);
        return Optional.empty();
    }

    public static void delete(MinecraftServer server, String id) {
        CompoundTag all = copyStorage(server);
        if (NbtAccess.hasCompound(all, id)) {
            all.remove(id);
            MEMORY.remove(id);
            server.getCommandStorage().set(STORAGE, all);
        }
    }

    public static Optional<CompiledNpc> get(MinecraftServer server, String id) {
        CompoundTag stored = storage(server);
        if (!NbtAccess.hasCompound(stored, id)) {
            return Optional.empty();
        }
        CompoundTag entry = NbtAccess.compound(stored, id);
        if (!NbtAccess.hasCompound(entry, PROGRAM_KEY)) {
            return Optional.empty();
        }
        try {
            return Optional.of(CompiledNpc.load(NbtAccess.compound(entry, PROGRAM_KEY)));
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read narrator {}", id, e);
            return Optional.empty();
        }
    }

    // only an existing narrator is changed: one deleted while its editor was open is not brought back
    public static boolean set(MinecraftServer server, String id, CompiledNpc npc) {
        CompoundTag all = copyStorage(server);
        if (!NbtAccess.hasCompound(all, id)) {
            return false;
        }
        NbtAccess.compound(all, id).put(PROGRAM_KEY, npc.save());
        server.getCommandStorage().set(STORAGE, all);
        return true;
    }

    // one instance per narrator while the server runs, so players talking to it at once share it
    public static MemoryStore memory(MinecraftServer server, String id) {
        CompoundTag stored = storage(server);
        if (!NbtAccess.hasCompound(stored, id)) {
            return new MemoryStore();
        }
        return MEMORY.computeIfAbsent(id, key -> {
            CompoundTag entry = NbtAccess.compound(stored, key);
            if (NbtAccess.hasCompound(entry, MEMORY_KEY)) {
                Optional<MemoryStore> read = MemoryStore.CODEC.parse(NbtOps.INSTANCE, NbtAccess.compound(entry, MEMORY_KEY))
                        .resultOrPartial(NpcAssembler.LOGGER::warn);
                if (read.isPresent()) {
                    return read.get();
                }
            }
            return new MemoryStore();
        });
    }

    public static void clear() {
        MEMORY.clear();
    }

    public static void setMemory(MinecraftServer server, String id, MemoryStore memory) {
        CompoundTag all = copyStorage(server);
        if (!NbtAccess.hasCompound(all, id)) {
            return;
        }
        MemoryStore.CODEC.encodeStart(NbtOps.INSTANCE, memory).resultOrPartial(NpcAssembler.LOGGER::warn)
                .ifPresent(tag -> {
                    NbtAccess.compound(all, id).put(MEMORY_KEY, tag);
                    server.getCommandStorage().set(STORAGE, all);
                });
    }

    // Read-only view of the storage (never mutate directly).
    private static CompoundTag storage(MinecraftServer server) {
        return server.getCommandStorage().get(STORAGE);
    }

    // Mutable copy: change it, then set it back on command storage.
    private static CompoundTag copyStorage(MinecraftServer server) {
        return storage(server).copy();
    }
}
