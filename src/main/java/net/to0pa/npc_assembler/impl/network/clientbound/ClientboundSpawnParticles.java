package net.to0pa.npc_assembler.impl.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketCodecs;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import org.jetbrains.annotations.ApiStatus;

// Runs a Particles block: particle id, position, amount, radius, speed, gravity.
@ApiStatus.Internal
public record ClientboundSpawnParticles(ResourceLocation particle, double x, double y, double z, int amount,
                                        float radius,
                                        float speed, float gravity, boolean customGravity) implements NpcPacket {
    // composite() only goes up to 6 fields, so the fields are grouped like vanilla does
    private record Pos(double x, double y, double z) {
        static final StreamCodec<RegistryFriendlyByteBuf, Pos> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.DOUBLE, Pos::x,
                ByteBufCodecs.DOUBLE, Pos::y,
                ByteBufCodecs.DOUBLE, Pos::z,
                Pos::new);
    }

    private record Spread(float radius, float speed, float gravity) {
        static final StreamCodec<RegistryFriendlyByteBuf, Spread> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Spread::radius,
                ByteBufCodecs.FLOAT, Spread::speed,
                ByteBufCodecs.FLOAT, Spread::gravity,
                Spread::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundSpawnParticles> STREAM_CODEC = StreamCodec.composite(
            PacketCodecs.RESOURCE_LOCATION, ClientboundSpawnParticles::particle,
            Pos.STREAM_CODEC, packet -> new Pos(packet.x, packet.y, packet.z),
            ByteBufCodecs.VAR_INT, ClientboundSpawnParticles::amount,
            Spread.STREAM_CODEC, packet -> new Spread(packet.radius, packet.speed, packet.gravity),
            ByteBufCodecs.BOOL, ClientboundSpawnParticles::customGravity,
            (particle, pos, amount, spread, customGravity) -> new ClientboundSpawnParticles(particle, pos.x, pos.y, pos.z,
                    amount, spread.radius, spread.speed, spread.gravity, customGravity));
    // the client-side handler is registered from client-only code (ClientPacketHandler.init), not here
    public static final CustomPacketPayload.Type<ClientboundSpawnParticles> TYPE = PacketRegistry.registerClientbound(ClientboundSpawnParticles.class, new CustomPacketPayload.Type<>(NpcAssembler.id("spawn_particles")), STREAM_CODEC);

    @Override
    public CustomPacketPayload.Type<ClientboundSpawnParticles> type() {
        return TYPE;
    }
}
