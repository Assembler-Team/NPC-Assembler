package net.to0pa.npc_assembler.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

//? if fabric {
import net.to0pa.npc_assembler.client.impl.fabric.FabricPlatformClientImpl;
//?}
//? if forge {
/*import net.to0pa.npc_assembler.client.impl.forge.ForgePlatformClientImpl;
*///?}
//? if neoforge {
/*import net.to0pa.npc_assembler.client.impl.neoforge.NeoForgePlatformClientImpl;
*///?}

/**
 * The client-only half of {@link net.to0pa.npc_assembler.Platform}: methods whose implementations need client classes, so they live in
 * the client source set and may only be called from client-only code (never from common classes -> dedicated
 * servers must not link them). The implementation is picked per loader with Stonecutter comments (see {@link #INSTANCE}).
 */
@ApiStatus.Internal
public interface PlatformClient {

    //? if fabric {
    PlatformClient INSTANCE = new FabricPlatformClientImpl();
    //?}
    //? if forge {
    /*PlatformClient INSTANCE = new ForgePlatformClientImpl();
     *///?}
    //? if neoforge {
    /*PlatformClient INSTANCE = new NeoForgePlatformClientImpl();
     *///?}

    /**
     * Attaches the client-side handler of a clientbound packet (called from {@code ClientPacketHandler.init},
     * via {@link net.to0pa.npc_assembler.impl.network.PacketRegistry#setClientboundHandler}).
     */
    <T extends NpcPacket> void registerClientboundHandler(CustomPacketPayload.Type<T> type, Consumer<T> clientHandler);

    /**
     * Sends a packet to the server. Only call on a client while connected, from client-only code
     * (see {@code ClientPacketDistributor}).
     */
    void sendToServer(NpcPacket packet);

    /**
     * Runs {@code listener} whenever client resources reload (startup, resource pack change, F3+T).
     * {@code listenerOwner} is the class the listener belongs to; loaders that key listeners by id (Fabric)
     * derive a unique id from it, the others ignore it (same pattern as the packet registration).
     * Client-only, called from client entry points.
     */
    void registerClientResourceReloadListener(Class<?> listenerOwner, Consumer<ResourceManager> listener);

    /**
     * Runs {@code prepare} off the render thread and {@code apply} on the render thread whenever client resources
     * reload (startup, resource pack change, F3+T).
     * Client-only, called from client entry points.
     */
    <T> void registerClientResourceReloadListener(Class<?> listenerOwner, Function<ResourceManager, T> prepare,
                                                  BiConsumer<T, ResourceManager> apply);

    /**
     * Registers the renderer of a mod entity type. Called from client-only code.
     */
    <T extends Entity> void registerEntityRenderer(Supplier<? extends EntityType<? extends T>> type, EntityRendererProvider<T> provider);
}
