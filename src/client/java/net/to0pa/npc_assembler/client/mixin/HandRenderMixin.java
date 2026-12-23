package net.to0pa.npc_assembler.client.mixin;

//? if >=26.1 {
/*import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The free camera of the editor's Choose position mode has no hands. Older versions have GameRenderer.setRenderHand for this.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(GameRenderer.class)
abstract class HandRenderMixin {
    @Definition(id = "itemInHandRenderer", field = "Lnet/minecraft/client/renderer/GameRenderer;itemInHandRenderer:Lnet/minecraft/client/renderer/ItemInHandRenderer;")
    @Definition(id = "renderHandsWithItems", method = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V")
    @Expression("this.itemInHandRenderer.renderHandsWithItems(?, ?, ?, ?, ?)")
    @WrapWithCondition(method = "renderItemInHand", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean npc_assembler$hideHandsFromPickerCamera(ItemInHandRenderer renderer, float partialTick, PoseStack poseStack,
                                                            SubmitNodeCollector collector, LocalPlayer player, int light) {
        return !PositionPicker.isActive();
    }
}
*///?}
