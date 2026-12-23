package net.to0pa.npc_assembler.client.impl.fabric;

//? if fabric {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
//?}
import net.to0pa.npc_assembler.client.ClientHooks;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@Entrypoint("client")
public final class NPCAssemblerFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientHooks.init();
        //? if >=26.1 {
        /*KeyMapping.Category.register(ClientHooks.KEY_CATEGORY.id());
        *///?}
        ClientHooks.KEYS.forEach(KeyBindingHelper::registerKeyBinding);
        ClientTickEvents.START_CLIENT_TICK.register(ClientHooks::onClientTick);
        //? if >=26.1 {
        /*LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
                PositionPicker.renderOutline(context.poseStack(), context.bufferSource(), context.levelState().cameraRenderState.pos));
        *///?} else {
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
                PositionPicker.renderOutline(context.matrixStack(), context.consumers(), context.camera().getPosition()));
        //?}
    }
}
//?}
