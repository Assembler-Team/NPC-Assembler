package net.to0pa.npc_assembler.impl.network.serverbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.server.Bundle;
import net.to0pa.npc_assembler.impl.server.ServerPacketHandler;
import org.jetbrains.annotations.ApiStatus;

// A change to the server-wide Bundle from the editor: add an entry, remove it, or replace it (a rename) with
// replacement (empty for the other actions). Entries are JSON text, see Bundle.
@ApiStatus.Internal
public record ServerboundBundle(Action action, String entry, String replacement) implements NpcPacket {
    public enum Action {
        ADD, REMOVE, REPLACE;

        static final StreamCodec<ByteBuf, Action> STREAM_CODEC = ByteBufCodecs.idMapper(
                index -> index >= 0 && index < values().length ? values()[index] : ADD, Action::ordinal);
    }

    private static final int MAX_PACKET_SIZE = 2 * 3 * Bundle.MAX_ENTRY_LENGTH + 64;

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundBundle> STREAM_CODEC = StreamCodec.composite(
            Action.STREAM_CODEC, ServerboundBundle::action,
            ByteBufCodecs.stringUtf8(Bundle.MAX_ENTRY_LENGTH), ServerboundBundle::entry,
            ByteBufCodecs.stringUtf8(Bundle.MAX_ENTRY_LENGTH), ServerboundBundle::replacement,
            ServerboundBundle::new);
    public static final CustomPacketPayload.Type<ServerboundBundle> TYPE = PacketRegistry.registerLargeServerbound(ServerboundBundle.class,
            new CustomPacketPayload.Type<>(NpcAssembler.id("bundle")), STREAM_CODEC, MAX_PACKET_SIZE, ServerPacketHandler::bundle);

    @Override
    public CustomPacketPayload.Type<ServerboundBundle> type() {
        return TYPE;
    }
}
