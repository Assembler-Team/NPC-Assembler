package net.to0pa.npc_assembler.impl.fabric;

//? if fabric {
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//? if >=26.1 {
/*import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
*///?} else {
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
//?}
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
//? if <1.21 {
/*import net.minecraft.network.FriendlyByteBuf;
*///?}
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//? if >=1.21 {
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//?} else {
/*import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
*///?}
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import java.util.Locale;
import java.util.Optional;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.to0pa.npc_assembler.impl.attachment.Attachment;

@ApiStatus.Internal
public class FabricPlatformImpl implements Platform {
    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    @Override
    public <R, T extends R> Supplier<T> register(Registry<R> registry, String name, Supplier<T> factory) {
        T value = Registry.register(registry, NpcAssembler.id(name), factory.get());
        return () -> value;
    }

    @Override
    public <T> Registry<T> createRegistry(ResourceKey<Registry<T>> key) {
        // not synced (no SYNCED attribute): both sides register the same block types at startup
        //~ if >=26.1 'createSimple' -> 'create'
        return FabricRegistryBuilder.createSimple(key).buildAndRegister();
    }

    @Override
    public CreativeModeTab.Builder creativeTabBuilder() {
        return FabricItemGroup.builder();
    }

    @Override
    public <T extends NpcPacket> void registerServerboundPacket(Class<T> packetClass,
                                                                CustomPacketPayload.Type<T> type,
                                                                StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                BiConsumer<T, ServerPlayer> handler) {
        //? if >=1.21 {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, ctx) -> handler.accept(payload, ctx.player()));
        //?} else {
        /*ServerPlayNetworking.registerGlobalReceiver(type.id(), (server, player, networkHandler, buf, sender) -> {
            T packet = codec.decode(new RegistryFriendlyByteBuf(buf, server.registryAccess()));
            server.execute(() -> handler.accept(packet, player));
        });
        *///?}
    }

    @Override
    public <T extends NpcPacket> void registerClientboundPacket(Class<T> packetClass,
                                                                CustomPacketPayload.Type<T> type,
                                                                StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        //? if >=1.21 {
        PayloadTypeRegistry.playS2C().register(type, codec);
        //?}
        // on 1.20.1 nothing to register: the receiver registered by the client-side handler covers it
    }

    @Override
    public <T> Attachment<T> createAttachment(ResourceLocation id, Codec<T> codec) {
        AttachmentType<T> type = AttachmentRegistry.createPersistent(id, codec);
        return new Attachment<>() {
            @Override
            public ResourceLocation id() {
                return id;
            }

            @Override
            public Optional<T> get(Entity entity) {
                return Optional.ofNullable(entity.getAttached(type));
            }

            @Override
            public void set(Entity entity, T value) {
                entity.setAttached(type, value);
            }

            @Override
            public void remove(Entity entity) {
                entity.removeAttached(type);
            }
        };
    }

    @Override
    public void registerLivingAttributes(Supplier<? extends EntityType<? extends LivingEntity>> type, Supplier<AttributeSupplier> attributes) {
        FabricDefaultAttributeRegistry.register(type.get(), attributes.get());
    }

    @Override
    public void sendToPlayer(ServerPlayer player, NpcPacket packet) {
        //? if >=1.21 {
        ServerPlayNetworking.send(player, packet);
        //?} else {
        /*FriendlyByteBuf buf = PacketByteBufs.create();
        PacketRegistry.codecForType(packet.type()).encode(new RegistryFriendlyByteBuf(buf, player.level().registryAccess()), packet);
        ServerPlayNetworking.send(player, packet.type().id(), buf);
        *///?}
    }

    @Override
    public RegistryFriendlyByteBuf createPacketBuffer(@Nullable ServerPlayer player) {
        if (player != null) {
            return new RegistryFriendlyByteBuf(Unpooled.buffer(), player.level().registryAccess());
        }
        // client only (sendToServer and split-packet reassembly). The factory is registered by client-only code
        return PacketRegistry.createClientBuffer();
    }

    @Override
    public void registerServerDataReloadListener(Class<?> listenerOwner, Consumer<ResourceManager> listener) {
        // Fabric rejects duplicate listener ids, so each listener gets its own id derived from its owner class
        registerReloadListener(PackType.SERVER_DATA, "server_data_reload/" + listenerOwner.getSimpleName().toLowerCase(Locale.ROOT), listener);
    }

    // public for the client source set's FabricPlatformClientImpl (different package now)
    public static void registerReloadListener(PackType type, String path, Consumer<ResourceManager> listener) {
        //? if >=26.1 {
        /*ResourceManagerReloadListener reloadListener = listener::accept;
        ResourceLoader.get(type).registerReloadListener(NpcAssembler.id(path), reloadListener);
        *///?} else {
        ResourceManagerHelper.get(type).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return NpcAssembler.id(path);
            }

            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                listener.accept(resourceManager);
            }
        });
        //?}
    }

    @Override
    public ServerPlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }
}
//?}
