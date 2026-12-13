package net.to0pa.npc_assembler.impl.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketCodecs;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// The server-wide Bundle of the editor's palette (see Bundle): sent before the editor opens and to every editor after
// a change. The client handler is registered from client-only code (ClientPacketHandler.init).
@ApiStatus.Internal
public record ClientboundSyncBundle(List<BlockPin> entries) implements NpcPacket {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundSyncBundle> STREAM_CODEC = StreamCodec.composite(
            PacketCodecs.fromCodecWithRegistries(BlockPin.ENTRIES_CODEC), ClientboundSyncBundle::entries,
            ClientboundSyncBundle::new);
    public static final CustomPacketPayload.Type<ClientboundSyncBundle> TYPE = PacketRegistry.registerLargeClientbound(
            ClientboundSyncBundle.class, new CustomPacketPayload.Type<>(NpcAssembler.id("sync_bundle")), STREAM_CODEC,
            PacketCodecs.MAX_LARGE_PACKET_SIZE);

    @Override
    public CustomPacketPayload.Type<ClientboundSyncBundle> type() {
        return TYPE;
    }
}
