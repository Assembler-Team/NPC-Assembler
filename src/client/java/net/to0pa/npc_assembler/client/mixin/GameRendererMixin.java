package net.to0pa.npc_assembler.client.mixin;

//? if fabric {
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
//? if >=1.21 {
import net.minecraft.client.DeltaTracker;
//?}
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// While choosing a position in the editor, the blueprint overlay is drawn instead of the HUD.
// Forge and NeoForge have events to cancel HUD layers, Fabric doesn't.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    //? if >=26.1 {
    /*@Definition(id = "minecraft", field = "Lnet/minecraft/client/renderer/GameRenderer;minecraft:Lnet/minecraft/client/Minecraft;")
    @Definition(id = "gui", field = "Lnet/minecraft/client/Minecraft;gui:Lnet/minecraft/client/gui/Gui;")
    @Definition(id = "extractRenderState", method = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V")
    @Expression("this.minecraft.gui.extractRenderState(?, ?)")
    @WrapWithCondition(method = "extractGui", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$positionPickerHud(Gui gui, GuiGraphics graphics, DeltaTracker deltaTracker) {
        return !PositionPicker.replacesHud();
    }
    *///?} elif >=1.21 {
    @Definition(id = "minecraft", field = "Lnet/minecraft/client/renderer/GameRenderer;minecraft:Lnet/minecraft/client/Minecraft;")
    @Definition(id = "gui", field = "Lnet/minecraft/client/Minecraft;gui:Lnet/minecraft/client/gui/Gui;")
    @Definition(id = "render", method = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V")
    @Expression("this.minecraft.gui.render(?, ?)")
    @WrapWithCondition(method = "render", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$positionPickerHud(Gui gui, GuiGraphics graphics, DeltaTracker deltaTracker) {
        return !PositionPicker.replacesHud();
    }
    //?} else {
    /*@Definition(id = "minecraft", field = "Lnet/minecraft/client/renderer/GameRenderer;minecraft:Lnet/minecraft/client/Minecraft;")
    @Definition(id = "gui", field = "Lnet/minecraft/client/Minecraft;gui:Lnet/minecraft/client/gui/Gui;")
    @Definition(id = "render", method = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;F)V")
    @Expression("this.minecraft.gui.render(?, ?)")
    @WrapWithCondition(method = "render", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$positionPickerHud(Gui gui, GuiGraphics graphics, float partialTick) {
        return !PositionPicker.replacesHud();
    }
    *///?}
}
//?}
