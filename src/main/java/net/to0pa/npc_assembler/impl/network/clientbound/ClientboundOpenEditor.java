package net.to0pa.npc_assembler.impl.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketCodecs;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.server.NpcTemplates;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;

// Sent when the block editor opens. Carries the NPC id, its module, templates and server-unknown block ids. For a
// narrator, entityId is -1 and narrator is its id (empty for an NPC).
@ApiStatus.Internal
public record ClientboundOpenEditor(int entityId, String narrator, CompiledNpc npc, List<NpcTemplates.TemplateEntry> templates,
                                    List<String> unknownOnServer) implements NpcPacket {
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundOpenEditor> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundOpenEditor::entityId,
            ByteBufCodecs.STRING_UTF8, ClientboundOpenEditor::narrator,
            PacketCodecs.fromCodecWithRegistries(CompiledNpc.CODEC), ClientboundOpenEditor::npc,
            PacketCodecs.fromCodecWithRegistries(NpcTemplates.TemplateEntry.CODEC).apply(ByteBufCodecs.list()), ClientboundOpenEditor::templates,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ClientboundOpenEditor::unknownOnServer,
            ClientboundOpenEditor::new);
    // the client-side handler is registered from client-only code (ClientPacketHandler.init), not here
    public static final CustomPacketPayload.Type<ClientboundOpenEditor> TYPE = PacketRegistry.registerLargeClientbound(ClientboundOpenEditor.class, new CustomPacketPayload.Type<>(NpcAssembler.id("open_editor")), STREAM_CODEC,
            PacketCodecs.MAX_LARGE_PACKET_SIZE);

    @Override
    public CustomPacketPayload.Type<ClientboundOpenEditor> type() {
        return TYPE;
    }
}
