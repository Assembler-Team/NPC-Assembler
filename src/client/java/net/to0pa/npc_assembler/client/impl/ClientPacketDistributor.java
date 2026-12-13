package net.to0pa.npc_assembler.client.impl;

import net.minecraft.nbt.CompoundTag;
import net.to0pa.npc_assembler.client.PlatformClient;
import net.to0pa.npc_assembler.impl.network.LargePayloads;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundProgram;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

// Sends serverbound (C2S) packets. Lives in the client source set (the transport needs client classes).
// oversized packets are split automatically (see LargePayloads).
@ApiStatus.Internal
public final class ClientPacketDistributor {
    private ClientPacketDistributor() {}

    public static void sendToServer(NpcPacket packet) {
        Objects.requireNonNull(packet, "Packet cannot be null");
        LargePayloads.sendToServer(packet, PlatformClient.INSTANCE::sendToServer);
    }

    // narrator: the narrator's id when editing one, else empty
    public static void saveProgram(int entityId, String narrator, CompoundTag program) {
        sendToServer(new ServerboundProgram(false, entityId, narrator, Packets.compress(program)));
    }

    public static void testProgram(int entityId, String narrator, CompoundTag program) {
        sendToServer(new ServerboundProgram(true, entityId, narrator, Packets.compress(program)));
    }
}
