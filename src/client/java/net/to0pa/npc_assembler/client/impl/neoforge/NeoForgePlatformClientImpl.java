package net.to0pa.npc_assembler.client.impl.neoforge;

//? if neoforge {
/*import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
//? if >=26.1 {
/^import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
^///?} else {
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
//?}
import net.to0pa.npc_assembler.client.PlatformClient;
import net.to0pa.npc_assembler.impl.neoforge.NeoForgePlatformImpl;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

@ApiStatus.Internal
public class NeoForgePlatformClientImpl implements PlatformClient {
    @Override
    public <T extends NpcPacket> void registerClientboundHandler(CustomPacketPayload.Type<T> type, Consumer<T> clientHandler) {
        // the client handler is attached by NeoForgePlatformImpl.registerClientboundPacket's playToClient call
    }

    @Override
    public void sendToServer(NpcPacket packet) {
        //? if >=26.1 {
        /^ClientPacketDistributor.sendToServer(packet);
        ^///?} else {
        PacketDistributor.sendToServer(packet);
        //?}
    }

    @Override
    public void registerClientResourceReloadListener(Class<?> listenerOwner, Consumer<ResourceManager> listener) {
        //~ if >=26.1 'RegisterClientReloadListenersEvent' -> 'AddClientReloadListenersEvent'
        NeoForgePlatformImpl.addLateAction(bus -> bus.addListener(RegisterClientReloadListenersEvent.class,
                //~ if >=26.1 'registerReloadListener(' -> 'addListener(NeoForgePlatformImpl.reloadListenerId("client_reload/", listenerOwner), '
                event -> event.registerReloadListener(NeoForgePlatformImpl.wrapReloadListener(listener))));
    }

    @Override
    public <T> void registerClientResourceReloadListener(Class<?> listenerOwner, Function<ResourceManager, T> prepare,
                                                         BiConsumer<T, ResourceManager> apply) {
        //~ if >=26.1 'RegisterClientReloadListenersEvent' -> 'AddClientReloadListenersEvent'
        NeoForgePlatformImpl.addLateAction(bus -> bus.addListener(RegisterClientReloadListenersEvent.class,
                //~ if >=26.1 'registerReloadListener(' -> 'addListener(NeoForgePlatformImpl.reloadListenerId("client_reload/", listenerOwner), '
                event -> event.registerReloadListener(new SimplePreparableReloadListener<T>() {
                    @Override
                    protected T prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
                        return prepare.apply(resourceManager);
                    }

                    @Override
                    protected void apply(T prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
                        apply.accept(prepared, resourceManager);
                    }
                })));
    }

    @Override
    public <T extends Entity> void registerEntityRenderer(Supplier<? extends EntityType<? extends T>> type, EntityRendererProvider<T> provider) {
        NeoForgePlatformImpl.addLateAction(bus -> bus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(type.get(), provider)));
    }
}
*///?}
