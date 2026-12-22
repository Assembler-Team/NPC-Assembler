package net.to0pa.npc_assembler.impl.fabric;

//? if fabric {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.InteractionResult;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.server.DialogManager;
import net.to0pa.npc_assembler.impl.server.NpcAssemblerCommand;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@Entrypoint
public final class NPCAssemblerFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        NpcAssembler.init();

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                DialogManager.onInteractEntity(player, level, hand, entity) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        // a left click trigger: the hit starts the chat instead of hurting the NPC
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                DialogManager.onAttackEntity(player, level, entity) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerTickEvents.END_SERVER_TICK.register(DialogManager::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> DialogManager.onLogout(handler.player));
        EntityTrackingEvents.START_TRACKING.register(NpcBehavior::onStartTracking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> DialogManager.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> NpcAssemblerCommand.register(dispatcher));
    }
}
//?}
