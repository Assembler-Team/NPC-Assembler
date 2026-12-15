package net.to0pa.npc_assembler.client.impl.forge;

//? if forge {
/*import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.to0pa.npc_assembler.client.ClientHooks;
import net.to0pa.npc_assembler.client.impl.WandModeBar;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ForgeClient {
    private ForgeClient() { }

    public static void init(IEventBus modBus) {
        ClientHooks.init();
        modBus.addListener((RegisterKeyMappingsEvent event) -> ClientHooks.KEYS.forEach(event::register));
        // the held-item name popup above the hotbar overlaps the wand's mode bar
        MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre event) -> {
            if (event.getOverlay().id().equals(VanillaGuiOverlay.ITEM_NAME.id()) && WandModeBar.isOpen(Minecraft.getInstance())) {
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                PositionPicker.renderOutline(event.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(),
                        event.getCamera().getPosition());
            }
        });
        // choosing a position in the editor: vanilla HUD overlays are hidden while the ImGui blueprint overlay shows
        MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre event) -> {
            if (PositionPicker.replacesHud()) {
                event.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) {
                ClientHooks.onClientTick(Minecraft.getInstance());
            }
        });
    }
}
*///?}
