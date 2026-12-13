package net.to0pa.npc_assembler.impl.server;

import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSyncBundle;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * The editor's Bundle: blocks added from the editor's right-click menu ("Add to the bundle") that every editor on the
 * server sees in the palette's Bundle category. Saved with the world in vanilla command storage
 * ({@code npc_assembler:bundle}), as a list ({@code entries}) of JSON strings in the same form as a pinned block of the
 * client's pinned_blocks.json: a block type id, or {"name": ..., "blocks": [...]} for blocks with their settings.
 * The server only keeps and sends the strings; the editor reads them.
 */
@ApiStatus.Internal
public final class Bundle {
    public static final ResourceLocation STORAGE = NpcAssembler.id("bundle");
    public static final int MAX_ENTRIES = 256;
    public static final int MAX_ENTRY_LENGTH = 256 * 1024;
    private static final String ENTRIES_KEY = "entries";

    private Bundle() {}

    public static List<String> entries(MinecraftServer server) {
        ListTag list = server.getCommandStorage().get(STORAGE).getList(ENTRIES_KEY, Tag.TAG_STRING);
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            entries.add(list.getString(i));
        }
        return entries;
    }

    private static void save(MinecraftServer server, List<String> entries) {
        CompoundTag all = server.getCommandStorage().get(STORAGE);
        ListTag list = new ListTag();
        for (String entry : entries) {
            list.add(StringTag.valueOf(entry));
        }
        all.put(ENTRIES_KEY, list);
        server.getCommandStorage().set(STORAGE, all);
    }

    private static boolean valid(String entry) {
        if (entry.isEmpty() || entry.length() > MAX_ENTRY_LENGTH) {
            return false;
        }
        try {
            JsonParser.parseString(entry);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Adds an entry at the end (nothing happens for one that is there already, or when the bundle is full).
    public static boolean add(MinecraftServer server, String entry) {
        List<String> entries = entries(server);
        if (!valid(entry) || entries.contains(entry) || entries.size() >= MAX_ENTRIES) {
            return false;
        }
        entries.add(entry);
        save(server, entries);
        return true;
    }

    public static boolean remove(MinecraftServer server, String entry) {
        List<String> entries = entries(server);
        if (!entries.remove(entry)) {
            return false;
        }
        save(server, entries);
        return true;
    }

    // Puts replacement where entry is (a renamed entry keeps its place).
    public static boolean replace(MinecraftServer server, String entry, String replacement) {
        List<String> entries = entries(server);
        int index = entries.indexOf(entry);
        if (index < 0 || !valid(replacement) || entries.contains(replacement)) {
            return false;
        }
        entries.set(index, replacement);
        save(server, entries);
        return true;
    }

    // Sends the bundle to one player (before the editor opens).
    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ClientboundSyncBundle(entries(player.server)));
    }

    // Sends the bundle to every player who can edit NPCs, after a change.
    public static void syncAll(MinecraftServer server) {
        ClientboundSyncBundle packet = new ClientboundSyncBundle(entries(server));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.canUseGameMasterBlocks()) {
                PacketDistributor.sendToPlayer(player, packet);
            }
        }
    }
}
