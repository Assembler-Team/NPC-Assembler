package net.to0pa.npc_assembler.client.impl.neoforge;

//? if neoforge {
/*import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.to0pa.npc_assembler.client.ClientHooks;
import net.to0pa.npc_assembler.client.impl.WandModeBar;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class NeoForgeClient {
    private NeoForgeClient() { }

    public static void init(IEventBus modBus) {
        ClientHooks.init();
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            //? if >=26.1 {
            /^event.registerCategory(ClientHooks.KEY_CATEGORY);
            ^///?}
            ClientHooks.KEYS.forEach(event::register);
        });
        // the held-item name popup above the hotbar overlaps the wand's mode bar
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre event) -> {
            if (event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME) && WandModeBar.isOpen(Minecraft.getInstance())) {
                event.setCanceled(true);
            }
        });
        //? if >=26.1 {
        /^NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterOpaqueFeatures event) ->
                PositionPicker.renderOutline(event.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(),
                        event.getLevelRenderState().cameraRenderState.pos));
        ^///?} else {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                PositionPicker.renderOutline(event.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(),
                        event.getCamera().getPosition());
            }
        });
        //?}
        // choosing a position in the editor: vanilla HUD layers are hidden while the ImGui blueprint overlay shows
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre event) -> {
            if (PositionPicker.replacesHud()) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> ClientHooks.onClientTick(Minecraft.getInstance()));
    }
}
*///?}
