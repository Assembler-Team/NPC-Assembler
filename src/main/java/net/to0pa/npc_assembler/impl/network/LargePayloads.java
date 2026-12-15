package net.to0pa.npc_assembler.impl.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundLargePart;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundLargePart;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

// Backport of fabric's large packet payload
@ApiStatus.Internal
public final class LargePayloads {
    // Vanilla disconnects serverbound payloads above 32767 bytes. At or under this a packet goes whole.
    public static final int MAX_UNSPLIT = 32000;
    public static final int MAX_PART = 30000;

    private static final Map<ResourceLocation, LargeType> SERVERBOUND = new HashMap<>();
    private static final Map<ResourceLocation, LargeType> CLIENTBOUND = new HashMap<>();
    private static final Map<UUID, Assembly> SERVER_PARTS = new HashMap<>();
    private static final Map<ResourceLocation, Assembly> CLIENT_PARTS = new HashMap<>();

    private LargePayloads() {}

    public static void registerServerbound(CustomPacketPayload.Type<?> type, IntSupplier maxPacketSize) {
        SERVERBOUND.put(type.id(), new LargeType(type, maxPacketSize));
    }

    public static void registerClientbound(CustomPacketPayload.Type<?> type, IntSupplier maxPacketSize) {
        CLIENTBOUND.put(type.id(), new LargeType(type, maxPacketSize));
    }

    public static void sendToServer(NpcPacket packet, Consumer<NpcPacket> transport) {
        LargeType large = SERVERBOUND.get(packet.type().id());
        if (large == null) {
            transport.accept(packet);
            return;
        }
        send(null, packet, large, Side.TO_SERVER, transport);
    }

    public static void sendToPlayer(ServerPlayer player, NpcPacket packet) {
        LargeType large = CLIENTBOUND.get(packet.type().id());
        if (large == null) {
            Platform.INSTANCE.sendToPlayer(player, packet);
            return;
        }
        send(player, packet, large, Side.TO_PLAYER, part -> Platform.INSTANCE.sendToPlayer(player, part));
    }

    private static void send(@Nullable ServerPlayer player, NpcPacket packet, LargeType large, Side side,
                             Consumer<NpcPacket> transport) {
        RegistryFriendlyByteBuf buffer = Platform.INSTANCE.createPacketBuffer(player);
        encode(packet, buffer);
        int size = buffer.readableBytes();
        if (size <= MAX_UNSPLIT) {
            buffer.release();
            transport.accept(packet);
            return;
        }
        int maxSize = large.maxPacketSize();
        if (size > maxSize) {
            buffer.release();
            NpcAssembler.LOGGER.error("Dropping {} packet of {} bytes, over its {} byte limit", packet.type().id(), size, maxSize);
            return;
        }
        byte[] data = new byte[size];
        buffer.readBytes(data);
        buffer.release();
        int parts = partCount(size);
        String payloadId = packet.type().id().toString();
        for (int i = 0; i < parts; i++) {
            byte[] chunk = Arrays.copyOfRange(data, i * MAX_PART, Math.min(size, (i + 1) * MAX_PART));
            NpcPacket part;
            if (side == Side.TO_SERVER) {
                part = new ServerboundLargePart(payloadId, i, parts, chunk);
            } else {
                part = new ClientboundLargePart(payloadId, i, parts, chunk);
            }
            transport.accept(part);
        }
    }

    // Only players who may edit NPCs have anything big to send, so parts from anyone else are dropped.
    // Each player has at most one packet being reassembled, which bounds the memory they can hold.
    public static void onServerboundPart(ServerboundLargePart part, ServerPlayer player) {
        if (!player.canUseGameMasterBlocks()) {
            SERVER_PARTS.remove(player.getUUID());
            return;
        }
        collect(SERVERBOUND, SERVER_PARTS, player.getUUID(), part.payloadId(), part.part(), part.parts(), part.data())
                .ifPresent(assembly -> {
                    RegistryFriendlyByteBuf buffer = Platform.INSTANCE.createPacketBuffer(player);
                    buffer.writeBytes(assembly.bytes());
                    dispatch(assembly.type, buffer, (type, packet) -> PacketRegistry.dispatchServerbound(type, packet, player));
                });
    }

    public static void onClientboundPart(ClientboundLargePart part) {
        ResourceLocation key = ResourceLocation.tryParse(part.payloadId());
        collect(CLIENTBOUND, CLIENT_PARTS, key, part.payloadId(), part.part(), part.parts(), part.data())
                .ifPresent(assembly -> {
                    RegistryFriendlyByteBuf buffer = Platform.INSTANCE.createPacketBuffer(null);
                    buffer.writeBytes(assembly.bytes());
                    dispatch(assembly.type, buffer, PacketRegistry::dispatchClientbound);
                });
    }

    // Drops what the player had sent of an unfinished packet.
    public static void forget(ServerPlayer player) {
        SERVER_PARTS.remove(player.getUUID());
    }

    public static void clearServerParts() {
        SERVER_PARTS.clear();
    }

    // Adds a part to the packet pending under key. Returns the assembly once every part has arrived.
    private static <K> Optional<Assembly> collect(Map<ResourceLocation, LargeType> types, Map<K, Assembly> pending, K key,
                                                  String payloadId, int part, int parts, byte[] data) {
        LargeType large = types.get(ResourceLocation.tryParse(payloadId));
        if (large == null) {
            NpcAssembler.LOGGER.warn("Dropping split packet {}, which is not registered as large", payloadId);
            pending.remove(key);
            return Optional.empty();
        }
        // checked before anything is allocated: parts comes from the other side and sizes an array
        int maxSize = large.maxPacketSize();
        if (parts <= 0 || parts > partCount(maxSize) || part < 0 || part >= parts) {
            NpcAssembler.LOGGER.warn("Dropping part {} of {} of split packet {}", part, parts, payloadId);
            pending.remove(key);
            return Optional.empty();
        }
        Assembly assembly = pending.get(key);
        // part 0 always starts over, so leftovers of a transfer cut off by a disconnect are not mixed in
        if (part == 0) {
            assembly = new Assembly(large.type, parts, maxSize);
            pending.put(key, assembly);
        }
        if (assembly == null || !assembly.add(large.type, part, parts, data)) {
            pending.remove(key);
            return Optional.empty();
        }
        if (!assembly.complete()) {
            return Optional.empty();
        }
        pending.remove(key);
        return Optional.of(assembly);
    }

    private static int partCount(int size) {
        return (int) ((size + (long) MAX_PART - 1) / MAX_PART);
    }

    // Decodes the reassembled bytes, releases buffer and hands the packet to action.
    private static void dispatch(CustomPacketPayload.Type<?> type, RegistryFriendlyByteBuf buffer,
                                 BiConsumer<CustomPacketPayload.Type<?>, NpcPacket> action) {
        NpcPacket packet;
        try {
            packet = decode(type, buffer);
        } catch (RuntimeException e) {
            NpcAssembler.LOGGER.warn("Dropping split packet {} that could not be decoded", type.id(), e);
            return;
        } finally {
            buffer.release();
        }
        action.accept(type, packet);
    }

    private static void encode(NpcPacket packet, RegistryFriendlyByteBuf buffer) {
        PacketRegistry.codecForType(packet.type()).encode(buffer, packet);
    }

    private static NpcPacket decode(CustomPacketPayload.Type<?> type, RegistryFriendlyByteBuf buffer) {
        return PacketRegistry.codecForType(type).decode(buffer);
    }

    private enum Side {
        TO_SERVER, TO_PLAYER
    }

    private static final class LargeType {
        private final CustomPacketPayload.Type<?> type;
        private final IntSupplier supplier;
        private int resolvedSize = -1;

        LargeType(CustomPacketPayload.Type<?> type, IntSupplier supplier) {
            this.type = type;
            this.supplier = supplier;
        }

        // The supplier is asked once, when first needed. Synchronized: client and server threads share this.
        synchronized int maxPacketSize() {
            if (resolvedSize < 0) {
                int size = supplier.getAsInt();
                if (size < 0) {
                    throw new IllegalArgumentException("Max packet size of " + type.id() + " must not be negative: " + size);
                }
                resolvedSize = size;
            }
            return resolvedSize;
        }
    }

    private static final class Assembly {
        private final CustomPacketPayload.Type<?> type;
        private final byte[][] chunks;
        private final int maxSize;
        private int received;
        private int size;

        Assembly(CustomPacketPayload.Type<?> type, int parts, int maxSize) {
            this.type = type;
            this.chunks = new byte[parts][];
            this.maxSize = maxSize;
        }

        // False when the part does not belong to this packet, was already received or makes it too big.
        boolean add(CustomPacketPayload.Type<?> partType, int index, int parts, byte[] data) {
            if (type != partType || parts != chunks.length || chunks[index] != null || data.length > maxSize - size) {
                return false;
            }
            chunks[index] = data;
            size += data.length;
            received++;
            return true;
        }

        boolean complete() {
            return received == chunks.length;
        }

        byte[] bytes() {
            byte[] data = new byte[size];
            int offset = 0;
            for (byte[] chunk : chunks) {
                System.arraycopy(chunk, 0, data, offset, chunk.length);
                offset += chunk.length;
            }
            return data;
        }
    }
}
