package net.to0pa.npc_assembler.impl.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

// Why an NPC's program stopped, for the editor to show on the block. The path is the block's place in the script:
// its index, then for every output gone into, the output and the index in it.
@ApiStatus.Internal
public record ClientboundProgramError(int entityId, List<Integer> path, String message) implements NpcPacket {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundProgramError> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundProgramError::entityId,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ClientboundProgramError::path,
            ByteBufCodecs.STRING_UTF8, ClientboundProgramError::message,
            ClientboundProgramError::new);
    public static final CustomPacketPayload.Type<ClientboundProgramError> TYPE = PacketRegistry.registerClientbound(
            ClientboundProgramError.class, new CustomPacketPayload.Type<>(NpcAssembler.id("program_error")), STREAM_CODEC);

    @Override
    public CustomPacketPayload.Type<ClientboundProgramError> type() {
        return TYPE;
    }
}
