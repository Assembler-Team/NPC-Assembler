package net.to0pa.npc_assembler.client.mixin;

//? if fabric {
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.to0pa.npc_assembler.client.impl.WandModeBar;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The held-item name popup above the hotbar overlaps the wand's mode bar, so it is skipped while the bar is shown.
// Forge and NeoForge cancel that HUD layer with an event instead.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(Gui.class)
abstract class GuiMixin {
    //? if >=26.1 {
    /*@Definition(id = "extractSelectedItemName", method = "Lnet/minecraft/client/gui/Gui;extractSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;)V")
    @Expression("this.extractSelectedItemName(?)")
    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$hideItemNameBehindWandModeBar(Gui gui, GuiGraphics graphics) {
        return !WandModeBar.isOpen(Minecraft.getInstance());
    }
    *///?} elif >=1.21 {
    @Definition(id = "renderSelectedItemName", method = "Lnet/minecraft/client/gui/Gui;renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;)V")
    @Expression("this.renderSelectedItemName(?)")
    @WrapWithCondition(method = "renderHotbarAndDecorations", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$hideItemNameBehindWandModeBar(Gui gui, GuiGraphics graphics) {
        return !WandModeBar.isOpen(Minecraft.getInstance());
    }
    //?} else {
    /*@Definition(id = "renderSelectedItemName", method = "Lnet/minecraft/client/gui/Gui;renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;)V")
    @Expression("this.renderSelectedItemName(?)")
    @WrapWithCondition(method = "render", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$hideItemNameBehindWandModeBar(Gui gui, GuiGraphics graphics) {
        return !WandModeBar.isOpen(Minecraft.getInstance());
    }
    *///?}
}
//?}
