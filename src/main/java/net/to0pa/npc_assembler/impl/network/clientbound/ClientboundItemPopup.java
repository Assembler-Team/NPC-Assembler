package net.to0pa.npc_assembler.impl.network.clientbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketCodecs;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.IntFunction;

@ApiStatus.Internal
public record ClientboundItemPopup(Kind kind, ItemSpec item) implements NpcPacket {
    public enum Kind {
        MISSING(0), HAS_ITEMS(1), GIFT(2);

        private static final IntFunction<Kind> BY_ID = ByIdMap.continuous(Kind::id, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
        public static final StreamCodec<ByteBuf, Kind> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, Kind::id);

        private final int id;

        Kind(int id) {
            this.id = id;
        }

        public int id() {
            return id;
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundItemPopup> STREAM_CODEC = StreamCodec.composite(
            Kind.STREAM_CODEC, ClientboundItemPopup::kind,
            PacketCodecs.fromCodecWithRegistries(ItemSpec.CODEC), ClientboundItemPopup::item,
            ClientboundItemPopup::new);
    // the client-side handler is registered from client-only code (ClientPacketHandler.init), not here
    public static final CustomPacketPayload.Type<ClientboundItemPopup> TYPE = PacketRegistry.registerLargeClientbound(ClientboundItemPopup.class, new CustomPacketPayload.Type<>(NpcAssembler.id("item_popup")), STREAM_CODEC,
            PacketCodecs.MAX_LARGE_PACKET_SIZE);

    public static void send(ServerPlayer player, Kind kind, ItemSpec item) {
        PacketDistributor.sendToPlayer(player, new ClientboundItemPopup(kind, item));
    }

    @Override
    public CustomPacketPayload.Type<ClientboundItemPopup> type() {
        return TYPE;
    }
}
