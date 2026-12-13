package net.to0pa.npc_assembler.impl.network.serverbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.server.Narrators;
import net.to0pa.npc_assembler.impl.server.ServerPacketHandler;
import org.jetbrains.annotations.ApiStatus;

// A compressed program from the editor: for the NPC entityId, or for a narrator when narrator (its id) is not empty.
@ApiStatus.Internal
public record ServerboundProgram(boolean test, int entityId, String narrator, byte[] data) implements NpcPacket {
    public static final int MAX_DATA_SIZE = 4 << 20;
    // the data plus room for the other fields
    private static final int MAX_PACKET_SIZE = MAX_DATA_SIZE + 16 + 3 * Narrators.MAX_WIRE_ID_LENGTH;

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundProgram> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ServerboundProgram::test,
            ByteBufCodecs.VAR_INT, ServerboundProgram::entityId,
            ByteBufCodecs.stringUtf8(Narrators.MAX_WIRE_ID_LENGTH), ServerboundProgram::narrator,
            ByteBufCodecs.byteArray(MAX_DATA_SIZE), ServerboundProgram::data,
            ServerboundProgram::new);
    public static final CustomPacketPayload.Type<ServerboundProgram> TYPE = PacketRegistry.registerLargeServerbound(ServerboundProgram.class,
            new CustomPacketPayload.Type<>(NpcAssembler.id("program")), STREAM_CODEC, MAX_PACKET_SIZE, ServerPacketHandler::program);

    @Override
    public CustomPacketPayload.Type<ServerboundProgram> type() {
        return TYPE;
    }
}
