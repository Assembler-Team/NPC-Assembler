package net.to0pa.npc_assembler.impl.forge;

//? if forge {
/*import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.client.impl.forge.ForgeClient;
import net.to0pa.npc_assembler.impl.server.NpcAssemblerCommand;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.server.DialogManager;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@Mod(NpcAssembler.MOD_ID)
public final class NPCAssemblerForge {
    @SuppressWarnings("removal")
    public NPCAssemblerForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        NpcAssembler.init();

        MinecraftForge.EVENT_BUS.addListener(NPCAssemblerForge::onInteract);
        // armor stands answer "interact at" first, so listen to that too
        MinecraftForge.EVENT_BUS.addListener(NPCAssemblerForge::onInteractAt);
        // a left click trigger: the hit starts the chat instead of hurting the NPC
        MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            if (DialogManager.onAttackEntity(event.getEntity(), event.getEntity().level(), event.getTarget())) {
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END && ServerLifecycleHooks.getCurrentServer() != null) {
                DialogManager.tick(ServerLifecycleHooks.getCurrentServer());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                DialogManager.onLogout(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                NpcBehavior.onStartTracking(event.getTarget(), player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> DialogManager.clear());
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> NpcAssemblerCommand.register(event.getDispatcher()));

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ForgeClient.init(modBus);
        }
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
}
*///?}
