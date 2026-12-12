package net.to0pa.npc_assembler;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.CreativeModeTab;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.to0pa.npc_assembler.impl.attachment.Attachment;
import net.to0pa.npc_assembler.impl.network.LargePayloads;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

//? if fabric {
import net.to0pa.npc_assembler.impl.fabric.FabricPlatformImpl;
//?}
//? if forge {
/*import net.to0pa.npc_assembler.impl.forge.ForgePlatformImpl;
*///?}
//? if neoforge {
/*import net.to0pa.npc_assembler.impl.neoforge.NeoForgePlatformImpl;
*///?}

/**
 * Everything that differs between Fabric, Forge and NeoForge goes through this interface.
 * The implementation is picked per loader with Stonecutter comments (see {@link #INSTANCE}).
 */
@ApiStatus.Internal
public interface Platform {

    //? if fabric {
    Platform INSTANCE = new FabricPlatformImpl();
    //?}
    //? if forge {
    /*Platform INSTANCE = new ForgePlatformImpl();
     *///?}
    //? if neoforge {
    /*Platform INSTANCE = new NeoForgePlatformImpl();
     *///?}

    /**
     * Whether the game runs from a development workspace rather than an installed one.
     */
    boolean isDevelopmentEnvironment();

    /**
     * The folder config files are in.
     */
    Path configDir();

    <R, T extends R> Supplier<T> register(Registry<R> registry, String name, Supplier<T> factory);

    /**
     * Creates one of the mod's custom registries (see {@link NpcAssemblerRegistries})
     * with the loader's API, ready to be filled with {@link Registry#register}.
     */
    <T> Registry<T> createRegistry(ResourceKey<Registry<T>> key);

    CreativeModeTab.Builder creativeTabBuilder();

    /**
     * Registers a serverbound (C2S) packet and its handler (called from {@link net.to0pa.npc_assembler.impl.network.PacketRegistry}).
     * {@code packetClass} is the packet record's class. Loaders that key codecs by class (Forge 1.20.1's
     * SimpleChannel) need it, the payload-based ones ignore it.
     */
    <T extends NpcPacket> void registerServerboundPacket(Class<T> packetClass,
                                                         CustomPacketPayload.Type<T> type,
                                                         StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                         BiConsumer<T, ServerPlayer> handler);

    /**
     * Registers a clientbound (S2C) packet with the loader (called from {@link net.to0pa.npc_assembler.impl.network.PacketRegistry}).
     * {@code packetClass} is the packet record's class. Loaders that key codecs by class need it.
     * The client-side handler is attached separately from client-only code (see {@code PlatformClient}).
     */
    <T extends NpcPacket> void registerClientboundPacket(Class<T> packetClass,
                                                         CustomPacketPayload.Type<T> type,
                                                         StreamCodec<? super RegistryFriendlyByteBuf, T> codec);

    /**
     * Like {@link #registerServerboundPacket}, for a packet that is split when it exceeds the vanilla payload limit.
     * The default splits with {@link LargePayloads}; a loader with a native splitter (Fabric API's
     * {@code registerLarge}) overrides this and passes the supplier on.
     */
    default <T extends NpcPacket> void registerLargeServerboundPacket(Class<T> packetClass,
                                                                      CustomPacketPayload.Type<T> type,
                                                                      StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                      IntSupplier maxPacketSizeSupplier,
                                                                      BiConsumer<T, ServerPlayer> handler) {
        LargePayloads.registerServerbound(type, maxPacketSizeSupplier);
        registerServerboundPacket(packetClass, type, codec, handler);
    }

    /**
     * Like {@link #registerClientboundPacket}, for a packet that is split when it exceeds the vanilla payload limit.
     * See {@link #registerLargeServerboundPacket}.
     */
    default <T extends NpcPacket> void registerLargeClientboundPacket(Class<T> packetClass,
                                                                      CustomPacketPayload.Type<T> type,
                                                                      StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                      IntSupplier maxPacketSizeSupplier) {
        LargePayloads.registerClientbound(type, maxPacketSizeSupplier);
        registerClientboundPacket(packetClass, type, codec);
    }

    void sendToPlayer(ServerPlayer player, NpcPacket packet);

    /**
     * A fresh buffer with this side's registry access, for encoding/decoding packets in the network layer:
     * from {@code player} on the server, from the client connection when {@code player} is null (client only).
     */
    RegistryFriendlyByteBuf createPacketBuffer(@Nullable ServerPlayer player);

    /**
     * Creates a persistent entity attachment (called from {@link net.to0pa.npc_assembler.impl.attachment.Attachments}).
     * Loaders whose attachment types must be registered in a registry event queue them there.
     */
    <T> Attachment<T> createAttachment(ResourceLocation id, Codec<T> codec);

    /**
     * Registers the default attributes of a mod entity type. A {@link LivingEntity} of the type
     * cannot be created without them.
     */
    void registerLivingAttributes(Supplier<? extends EntityType<? extends LivingEntity>> type, Supplier<AttributeSupplier> attributes);

    /**
     * Runs {@code listener} whenever server data reloads (startup and {@code /reload}), for data pack files.
     * {@code listenerOwner} is the class the listener belongs to; loaders that key listeners by id (Fabric)
     * derive a unique id from it, the others ignore it (same pattern as the packet registration).
     */
    void registerServerDataReloadListener(Class<?> listenerOwner, Consumer<ResourceManager> listener);

    /**
     * The loader's fake player with {@code profile} in {@code level}, so the World blocks can click, place
     * and break blocks the way a player would (protection mods recognize it as a fake player).
     * It is shared: set its position and hand before each use.
     */
    ServerPlayer fakePlayer(ServerLevel level, GameProfile profile);
}
