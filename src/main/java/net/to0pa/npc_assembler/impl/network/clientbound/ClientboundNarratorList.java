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

// Opens the Narrators screen (or refreshes it when it is open) with every narrator's id. The problem is a translation
// key telling why the last Add failed, empty when nothing went wrong.
@ApiStatus.Internal
public record ClientboundNarratorList(List<String> ids, String problem) implements NpcPacket {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundNarratorList> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ClientboundNarratorList::ids,
            ByteBufCodecs.STRING_UTF8, ClientboundNarratorList::problem,
            ClientboundNarratorList::new);
    public static final CustomPacketPayload.Type<ClientboundNarratorList> TYPE = PacketRegistry.registerClientbound(
            ClientboundNarratorList.class, new CustomPacketPayload.Type<>(NpcAssembler.id("narrator_list")), STREAM_CODEC);

    @Override
    public CustomPacketPayload.Type<ClientboundNarratorList> type() {
        return TYPE;
    }
}
