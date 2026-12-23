package net.to0pa.npc_assembler.impl.neoforge;

//? if neoforge {
/*import io.netty.buffer.Unpooled;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.common.NeoForge;
//? if >=26.1 {
/^import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
^///?} else {
import net.neoforged.neoforge.event.AddReloadListenerEvent;
//?}
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.attachment.Attachment;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.server.NpcAssemblerCommand;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.server.DialogManager;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
//? if >=26.1 {
/^import java.util.Locale;
^///?}
import java.util.Map;
import java.util.Optional;
import net.neoforged.fml.loading.FMLPaths;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

@ApiStatus.Internal
public class NeoForgePlatformImpl implements Platform {
    // The mod event bus, set by the @Mod constructor. Registrations that need it before that are
    // queued through addLateAction and run once it is known.
    public static IEventBus EVENT_BUS = null;
    private static final List<Consumer<IEventBus>> LATE_ACTIONS = new ArrayList<>();

    private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new HashMap<>();

    public static void addLateAction(Consumer<IEventBus> action) {
        if (EVENT_BUS != null) {
            action.accept(EVENT_BUS);
        } else {
            LATE_ACTIONS.add(action);
        }
    }

    public static void runLateActions() {
        for (Consumer<IEventBus> action : LATE_ACTIONS) {
            action.accept(EVENT_BUS);
        }
        LATE_ACTIONS.clear();
    }

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(NeoForgePlatformImpl::onInteract);
        // armor stands answer "interact at" first, so listen to that too
        NeoForge.EVENT_BUS.addListener(NeoForgePlatformImpl::onInteractAt);
        // a left click trigger: the hit starts the chat instead of hurting the NPC
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            if (DialogManager.onAttackEntity(event.getEntity(), event.getEntity().level(), event.getTarget())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> DialogManager.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                DialogManager.onLogout(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                NpcBehavior.onStartTracking(event.getTarget(), player);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> DialogManager.clear());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> NpcAssemblerCommand.register(event.getDispatcher()));
    }

    private static void onInteractAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (DialogManager.onInteractEntity(event.getEntity(), event.getLevel(), event.getHand(), event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (DialogManager.onInteractEntity(event.getEntity(), event.getLevel(), event.getHand(), event.getTarget())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static IEventBus modBus() {
        return ModLoadingContext.get().getActiveContainer().getEventBus();
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        //~ if >=26.1 '.production' -> '.isProduction()'
        return !FMLEnvironment.production;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R, T extends R> Supplier<T> register(Registry<R> registry, String name, Supplier<T> factory) {
        DeferredRegister<R> register = (DeferredRegister<R>) registers.computeIfAbsent(registry.key(), key -> {
            DeferredRegister<R> created = DeferredRegister.create(registry.key(), NpcAssembler.MOD_ID);
            created.register(modBus());
            return created;
        });
        return register.register(name, factory);
    }

    @Override
    public <T> Registry<T> createRegistry(ResourceKey<Registry<T>> key) {
        // created eagerly. NewRegistryEvent (which fires after the mod constructors) only adds it
        // to the loader's registry manager, which freezes it later. Not synced: both sides
        // register the same block types at startup.
        Registry<T> registry = new RegistryBuilder<>(key).sync(false).create();
        modBus().addListener(NewRegistryEvent.class, event -> event.register(registry));
        return registry;
    }

    @Override
    public CreativeModeTab.Builder creativeTabBuilder() {
        return CreativeModeTab.builder();
    }

    @Override
    public <T extends NpcPacket> void registerServerboundPacket(Class<T> packetClass,
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            BiConsumer<T, ServerPlayer> handler) {
        addLateAction(bus -> bus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToServer(type, codec, (payload, ctx) ->
                    ctx.enqueueWork(() -> handler.accept(payload, (ServerPlayer) ctx.player())));
        }));
    }

    @Override
    public <T extends NpcPacket> void registerClientboundPacket(Class<T> packetClass,
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        addLateAction(bus -> bus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            PayloadRegistrar registrar = event.registrar("1");
            // the handler is resolved from PacketRegistry's client handlers only when a packet arrives (client only), never on a server
            registrar.playToClient(type, codec, (payload, ctx) ->
                    ctx.enqueueWork(() -> PacketRegistry.dispatchClientbound(type, payload)));
        }));
    }

    @Override
    public <T> Attachment<T> createAttachment(ResourceLocation id, Codec<T> codec) {
        //~ if >=26.1 '(codec)' -> '(codec.fieldOf("value"))'
        AttachmentType<T> type = AttachmentType.<T>builder(holder -> null).serialize(codec).build();
        // the ATTACHMENT_TYPES registry does not exist before the RegisterEvent fires
        addLateAction(bus -> bus.addListener(RegisterEvent.class,
                event -> event.register(NeoForgeRegistries.ATTACHMENT_TYPES.key(), id, () -> type)));
        return new Attachment<>() {
            @Override
            public ResourceLocation id() {
                return id;
            }

            @SuppressWarnings("unchecked")
            private AttachmentType<T> registeredType() {
                return (AttachmentType<T>) NeoForgeRegistries.ATTACHMENT_TYPES.get(id);
            }

            @Override
            public Optional<T> get(Entity entity) {
                return Optional.ofNullable(entity.getExistingDataOrNull(registeredType()));
            }

            @Override
            public void set(Entity entity, T value) {
                entity.setData(registeredType(), value);
            }

            @Override
            public void remove(Entity entity) {
                entity.removeData(registeredType());
            }
        };
    }

    @Override
    public void registerLivingAttributes(Supplier<? extends EntityType<? extends LivingEntity>> type, Supplier<AttributeSupplier> attributes) {
        addLateAction(bus -> bus.addListener(EntityAttributeCreationEvent.class, event -> event.put(type.get(), attributes.get())));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, NpcPacket packet) {
        PacketDistributor.sendToPlayer(player, packet);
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
        //? if >=26.1 {
        /^NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent event) ->
                event.addListener(reloadListenerId("server_data_reload/", listenerOwner), wrapReloadListener(listener)));
        ^///?} else {
        // the owner class only matters where listeners have unique ids; this event takes any listener
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(wrapReloadListener(listener)));
        //?}
    }

    //? if >=26.1 {
    /^// public for the client source set's NeoForgePlatformClientImpl
    public static ResourceLocation reloadListenerId(String prefix, Class<?> listenerOwner) {
        return NpcAssembler.id(prefix + listenerOwner.getSimpleName().toLowerCase(Locale.ROOT));
    }
    ^///?}

    // public for the client source set's NeoForgePlatformClientImpl (different package now)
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
