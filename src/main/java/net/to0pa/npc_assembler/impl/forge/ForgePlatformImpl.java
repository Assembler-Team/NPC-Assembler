package net.to0pa.npc_assembler.impl.forge;

//? if forge {
/*import io.netty.buffer.Unpooled;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import com.mojang.authlib.GameProfile;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.attachment.Attachment;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraftforge.fml.loading.FMLPaths;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

@ApiStatus.Internal
public class ForgePlatformImpl implements Platform {
    private static final String PROTOCOL = "1";
    // public for the client source set's ForgePlatformClientImpl (different package now)
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            NpcAssembler.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private final IEventBus modBus;
    private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new HashMap<>();

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return !FMLEnvironment.production;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R, T extends R> Supplier<T> register(Registry<R> registry, String name, Supplier<T> factory) {
        DeferredRegister<R> register = (DeferredRegister<R>) registers.computeIfAbsent(registry.key(), key -> {
            DeferredRegister<R> created = DeferredRegister.create(registry.key(), NpcAssembler.MOD_ID);
            created.register(modBus);
            return created;
        });
        return register.register(name, factory);
    }

    private final List<Registry<?>> customRegistries = new ArrayList<>();

    @SuppressWarnings("removal")
    public ForgePlatformImpl() {
        this.modBus = FMLJavaModLoadingContext.get().getModEventBus();
        // nobody freezes a standalone MappedRegistry. Vanilla Registry.get needs bound holders, which
        // only freeze() creates. Freeze once every mod has registered (constructors + register events
        // are done by common setup), before anything looks a block type up.
        modBus.addListener((FMLCommonSetupEvent event) -> customRegistries.forEach(Registry::freeze));
    }

    @Override
    public <T> Registry<T> createRegistry(ResourceKey<Registry<T>> key) {
        // Forge 1.20.1's NewRegistryEvent only yields IForgeRegistry, not a vanilla Registry, and we
        // need neither root registration nor syncing, so use Mojang's MappedRegistry directly.
        Registry<T> registry = new MappedRegistry<>(key, Lifecycle.stable());
        customRegistries.add(registry);
        return registry;
    }

    @Override
    public CreativeModeTab.Builder creativeTabBuilder() {
        return CreativeModeTab.builder();
    }

    private int packetIndex;

    @Override
    public <T extends NpcPacket> void registerServerboundPacket(Class<T> packetClass,
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            BiConsumer<T, ServerPlayer> handler) {
        registerOne(packetClass, codec, NetworkDirection.PLAY_TO_SERVER,
                (packet, context) -> handler.accept(packet, context.get().getSender()));
    }

    @Override
    public <T extends NpcPacket> void registerClientboundPacket(Class<T> packetClass,
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        // the handler is resolved from PacketRegistry's client handlers only when a packet arrives (client only), never on a server
        registerOne(packetClass, codec, NetworkDirection.PLAY_TO_CLIENT, (packet, context) -> PacketRegistry.dispatchClientbound(type, packet));
    }

    @SuppressWarnings("unchecked")
    private <T extends NpcPacket> void registerOne(Class<T> packetClass, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            NetworkDirection direction,
            BiConsumer<T, Supplier<NetworkEvent.Context>> consumer) {
        // the channel keys its codecs by message class, so each packet needs its own record class here
        CHANNEL.messageBuilder(packetClass, packetIndex++, direction)
                .encoder((packet, buf) -> codec.encode(new RegistryFriendlyByteBuf(buf, null), (T) packet))
                .decoder(buf -> codec.decode(new RegistryFriendlyByteBuf(buf, null)))
                .consumerMainThread((packet, context) -> consumer.accept((T) packet, context))
                .add();
    }

    @Override
    public <T> Attachment<T> createAttachment(ResourceLocation id, Codec<T> codec) {
        // Forge 1.20.1 has no attachment API. Its persistent entity data (saved inside the entity's
        // own NBT as ForgeData) is the platform equivalent
        return new PersistentDataAttachment<>(id, codec);
    }

    // An attachment stored in the entity's Forge persistent data, parsed at most once per entity.
    private static final class PersistentDataAttachment<T> implements Attachment<T> {
        private final ResourceLocation id;
        private final Codec<T> codec;
        private final Map<Entity, Optional<T>> cache = new WeakHashMap<>();

        private PersistentDataAttachment(ResourceLocation id, Codec<T> codec) {
            this.id = id;
            this.codec = codec;
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public Optional<T> get(Entity entity) {
            if (cache.containsKey(entity)) {
                return cache.get(entity);
            }
            CompoundTag data = entity.getPersistentData();
            Optional<T> value = Optional.empty();
            if (data.contains(id.toString(), Tag.TAG_COMPOUND)) {
                CompoundTag compound = data.getCompound(id.toString());
                value = codec.parse(NbtOps.INSTANCE, compound).resultOrPartial(NpcAssembler.LOGGER::warn);
            }
            cache.put(entity, value);
            return value;
        }

        @Override
        public void set(Entity entity, T value) {
            cache.put(entity, Optional.of(value));
            CompoundTag data = entity.getPersistentData();
            codec.encodeStart(NbtOps.INSTANCE, value).resultOrPartial(NpcAssembler.LOGGER::warn)
                    .ifPresent(tag -> data.put(id.toString(), tag));
        }

        @Override
        public void remove(Entity entity) {
            cache.remove(entity);
            entity.getPersistentData().remove(id.toString());
        }
    }

    @Override
    public void registerLivingAttributes(Supplier<? extends EntityType<? extends LivingEntity>> type, Supplier<AttributeSupplier> attributes) {
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(type.get(), attributes.get()));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, NpcPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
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
        // the owner class only matters on Fabric (unique listener ids); Forge events take any listener
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(wrapReloadListener(listener)));
    }

    // public for the client source set's ForgePlatformClientImpl (different package now)
    public static PreparableReloadListener wrapReloadListener(Consumer<ResourceManager> listener) {
        return new SimplePreparableReloadListener<Void>() {
            @Override
            protected @Nullable Void prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(Void prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
                listener.accept(resourceManager);
            }
        };
    }

    @Override
    public ServerPlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }
}
*///?}
