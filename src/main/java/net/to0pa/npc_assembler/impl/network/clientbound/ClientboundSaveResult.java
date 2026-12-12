package net.to0pa.npc_assembler.impl.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import org.jetbrains.annotations.ApiStatus;

// Whether the server took the editor's program. The problem is a translation key, empty when it was saved.
@ApiStatus.Internal
public record ClientboundSaveResult(int entityId, String problem, String detail) implements NpcPacket {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundSaveResult> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundSaveResult::entityId,
            ByteBufCodecs.STRING_UTF8, ClientboundSaveResult::problem,
            ByteBufCodecs.STRING_UTF8, ClientboundSaveResult::detail,
            ClientboundSaveResult::new);
    public static final CustomPacketPayload.Type<ClientboundSaveResult> TYPE = PacketRegistry.registerClientbound(
            ClientboundSaveResult.class, new CustomPacketPayload.Type<>(NpcAssembler.id("save_result")), STREAM_CODEC);

    public static ClientboundSaveResult saved(int entityId) {
        return new ClientboundSaveResult(entityId, "", "");
    }

    @Override
    public CustomPacketPayload.Type<ClientboundSaveResult> type() {
        return TYPE;
    }
}
