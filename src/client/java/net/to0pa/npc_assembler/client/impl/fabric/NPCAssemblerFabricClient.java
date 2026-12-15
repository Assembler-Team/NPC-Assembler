package net.to0pa.npc_assembler.client.impl.fabric;

//? if fabric {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.to0pa.npc_assembler.client.ClientHooks;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@Entrypoint("client")
public final class NPCAssemblerFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientHooks.init();
        ClientHooks.KEYS.forEach(KeyBindingHelper::registerKeyBinding);
        ClientTickEvents.START_CLIENT_TICK.register(ClientHooks::onClientTick);
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
                PositionPicker.renderOutline(context.matrixStack(), context.consumers(), context.camera().getPosition()));
    }
}
//?}
