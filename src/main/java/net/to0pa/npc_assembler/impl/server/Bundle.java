package net.to0pa.npc_assembler.impl.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import net.to0pa.npc_assembler.impl.network.PacketCodecs;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSyncBundle;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import org.jetbrains.annotations.ApiStatus;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The editor's server-wide Bundle: blocks added from the editor's right-click menu ("Add to the bundle") that every
 * editor on the server sees in the palette's Bundle category. Saved with the world in vanilla command storage
 * ({@code npc_assembler:bundle}) via {@link BlockPin#ENTRIES_CODEC}.
 */
@ApiStatus.Internal
public final class Bundle {
    public static final ResourceLocation STORAGE = NpcAssembler.id("bundle");
    public static final int MAX_ENTRIES = 256;
    // Stay well under MAX_LARGE_PACKET_SIZE so ClientboundSyncBundle never exceeds the wire limit.
    public static final int MAX_BUNDLE_BYTES = PacketCodecs.MAX_LARGE_PACKET_SIZE / 2;
    public static final int MAX_ENTRY_BYTES = 512 * 1024;

    private Bundle() {}

    public static List<BlockPin> entries(MinecraftServer server) {
        CompoundTag tag = server.getCommandStorage().get(STORAGE);
        if (tag.isEmpty()) {
            return new ArrayList<>();
        }
        return BlockPin.ENTRIES_CODEC.parse(NbtOps.INSTANCE, tag)
                .resultOrPartial(NpcAssembler.LOGGER::warn)
                .map(ArrayList::new)
                .orElseGet(ArrayList::new);
    }

    private static boolean save(MinecraftServer server, List<BlockPin> entries) {
        Optional<CompoundTag> encoded = BlockPin.ENTRIES_CODEC.encodeStart(NbtOps.INSTANCE, entries)
                .resultOrPartial(NpcAssembler.LOGGER::warn)
                .filter(CompoundTag.class::isInstance)
                .map(CompoundTag.class::cast);
        if (encoded.isEmpty() || nbtByteSize(encoded.get()) > MAX_BUNDLE_BYTES) {
            return false;
        }
        server.getCommandStorage().set(STORAGE, encoded.get());
        return true;
    }

    private static int nbtByteSize(CompoundTag tag) {
        CountingOutputStream counter = new CountingOutputStream();
        try (DataOutputStream out = new DataOutputStream(counter)) {
            NbtIo.write(tag, out);
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        }
        return counter.bytes;
    }

    // Adds an entry at the end (rejected if invalid, duplicate, full, or over the byte cap).
    public static boolean add(MinecraftServer server, BlockPin entry) {
        if (!entry.valid()) {
            return false;
        }
        List<BlockPin> entries = entries(server);
        if (entries.size() >= MAX_ENTRIES || indexOf(entries, entry) >= 0) {
            return false;
        }
        entries.add(entry);
        return save(server, entries);
    }

    public static boolean remove(MinecraftServer server, BlockPin entry) {
        List<BlockPin> entries = entries(server);
        int index = indexOf(entries, entry);
        if (index < 0) {
            return false;
        }
        entries.remove(index);
        return save(server, entries);
    }

    // Renames a data entry in place.
    public static boolean rename(MinecraftServer server, BlockPin entry, String name) {
        List<BlockPin> entries = entries(server);
        int index = indexOf(entries, entry);
        if (index < 0 || !(entries.get(index) instanceof BlockPin.Data existing)) {
            return false;
        }
        BlockPin.Data renamed = existing.withName(name);
        if (renamed.name().equals(existing.name())) {
            return false;
        }
        entries.set(index, renamed);
        return save(server, entries);
    }

    private static int indexOf(List<BlockPin> entries, BlockPin target) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).sameContent(target)) {
                return i;
            }
        }
        return -1;
    }

    // Sends the bundle to one player (before the editor opens).
    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ClientboundSyncBundle(entries(EntityAccess.level(player).getServer())));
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

    private static final class CountingOutputStream extends OutputStream {
        int bytes;

        @Override
        public void write(int value) {
            bytes++;
        }

        @Override
        public void write(byte[] buffer, int offset, int length) {
            bytes += length;
        }
    }
}
