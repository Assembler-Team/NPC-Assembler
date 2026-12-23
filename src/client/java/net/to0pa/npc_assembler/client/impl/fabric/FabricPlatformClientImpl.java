package net.to0pa.npc_assembler.client.impl.fabric;

//? if fabric {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
//? if >=26.1 {
/*import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
*///?} else {
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
//?}
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.client.PlatformClient;
import net.to0pa.npc_assembler.impl.fabric.FabricPlatformImpl;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import org.jetbrains.annotations.ApiStatus;
//? if <1.21 {
/*import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
*///?}

import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

@ApiStatus.Internal
public class FabricPlatformClientImpl implements PlatformClient {
    @Override
    public <T extends NpcPacket> void registerClientboundHandler(CustomPacketPayload.Type<T> type, Consumer<T> clientHandler) {
        //? if >=1.21 {
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, ctx) -> clientHandler.accept(payload));
        //?} else {
        /*ClientPlayNetworking.registerGlobalReceiver(type.id(), (client, networkHandler, buf, sender) -> {
            T packet = PacketRegistry.<T>codecForType(type).decode(new RegistryFriendlyByteBuf(buf, null));
            client.execute(() -> clientHandler.accept(packet));
        });
        *///?}
    }

    @Override
    public void sendToServer(NpcPacket packet) {
        //? if >=1.21 {
        ClientPlayNetworking.send(packet);
        //?} else {
        /*FriendlyByteBuf buf = PacketByteBufs.create();
        PacketRegistry.codecForType(packet.type()).encode(new RegistryFriendlyByteBuf(buf, null), packet);
        ClientPlayNetworking.send(packet.type().id(), buf);
        *///?}
    }

    @Override
    public void registerClientResourceReloadListener(Class<?> listenerOwner, Consumer<ResourceManager> listener) {
        // Fabric rejects duplicate listener ids, so each listener gets its own id derived from its owner class
        FabricPlatformImpl.registerReloadListener(PackType.CLIENT_RESOURCES, "client_reload/" + listenerOwner.getSimpleName().toLowerCase(Locale.ROOT), listener);
    }

    @Override
    public <T> void registerClientResourceReloadListener(Class<?> listenerOwner, Function<ResourceManager, T> prepare,
                                                         BiConsumer<T, ResourceManager> apply) {
        ResourceLocation id = NpcAssembler.id("client_reload/" + listenerOwner.getSimpleName().toLowerCase(Locale.ROOT));
        //? if >=26.1 {
        /*ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id, new IdentifiablePreparableReloadListener<>(id, prepare, apply));
        *///?} else {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new IdentifiablePreparableReloadListener<>(id, prepare, apply));
        //?}
    }

    @Override
    public <T extends Entity> void registerEntityRenderer(Supplier<? extends EntityType<? extends T>> type, EntityRendererProvider<T> provider) {
        EntityRendererRegistry.register(type.get(), provider);
    }

    private static final class IdentifiablePreparableReloadListener<T> extends SimplePreparableReloadListener<T>
            /*? if <26.1 {*/ implements IdentifiableResourceReloadListener /*?}*/ {
        private final ResourceLocation id;
        private final Function<ResourceManager, T> prepareAction;
        private final BiConsumer<T, ResourceManager> applyAction;

        private IdentifiablePreparableReloadListener(ResourceLocation id, Function<ResourceManager, T> prepareAction,
                                                     BiConsumer<T, ResourceManager> applyAction) {
            this.id = id;
            this.prepareAction = prepareAction;
            this.applyAction = applyAction;
        }

        //? if <26.1 {
        @Override
        public ResourceLocation getFabricId() {
            return id;
        }
        //?}

        @Override
        protected T prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
            return prepareAction.apply(resourceManager);
        }

        @Override
        protected void apply(T prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
            applyAction.accept(prepared, resourceManager);
        }
    }
}
//?}
