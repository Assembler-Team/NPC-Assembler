package net.to0pa.npc_assembler.client.impl;

import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import org.jetbrains.annotations.ApiStatus;

/**
 * Full screen textures drawn in ImGuiHudEvents.BACKGROUND behind dialogs and HUD elements.
 */
@ApiStatus.Internal
public final class ScreenOverlays {
    /** Shown while choosing a position for the editor. */
    public static final ResourceLocation POSITION_PICKER = NpcAssembler.id("textures/misc/position_picker_outline.png");
    /** Shown while testing a chat from the editor. */
    public static final ResourceLocation TEST = NpcAssembler.id("textures/misc/test_outline.png");

    private ScreenOverlays() {}

    public static void render(ImDrawList drawList, ResourceLocation texture) {
        float width = ImGui.getIO().getDisplaySizeX();
        float height = ImGui.getIO().getDisplaySizeY();
        if (width <= 0.0F || height <= 0.0F) {
            return;
        }
        ImGuiTextures.of(texture).draw(drawList, 0.0F, 0.0F, width, height);
    }
}
