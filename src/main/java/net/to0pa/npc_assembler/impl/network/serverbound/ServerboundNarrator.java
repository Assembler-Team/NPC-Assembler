package net.to0pa.npc_assembler.impl.network.serverbound;

import io.netty.buffer.ByteBuf;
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

// What the Narrators screen asks for: the list again, a new narrator, deleting one, its editor, or a new ID for it
// (newId, empty for the other actions).
@ApiStatus.Internal
public record ServerboundNarrator(Action action, String id, String newId) implements NpcPacket {
    public ServerboundNarrator(Action action, String id) {
        this(action, id, "");
    }

    public enum Action {
        LIST, CREATE, DELETE, EDIT, RENAME;

        static final StreamCodec<ByteBuf, Action> STREAM_CODEC = ByteBufCodecs.idMapper(
                index -> index >= 0 && index < values().length ? values()[index] : LIST, Action::ordinal);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundNarrator> STREAM_CODEC = StreamCodec.composite(
            Action.STREAM_CODEC, ServerboundNarrator::action,
            ByteBufCodecs.stringUtf8(Narrators.MAX_WIRE_ID_LENGTH), ServerboundNarrator::id,
            ByteBufCodecs.stringUtf8(Narrators.MAX_WIRE_ID_LENGTH), ServerboundNarrator::newId,
            ServerboundNarrator::new);
    public static final CustomPacketPayload.Type<ServerboundNarrator> TYPE = PacketRegistry.registerServerbound(ServerboundNarrator.class,
            new CustomPacketPayload.Type<>(NpcAssembler.id("narrator")), STREAM_CODEC, ServerPacketHandler::narrator);

    @Override
    public CustomPacketPayload.Type<ServerboundNarrator> type() {
        return TYPE;
    }
}
