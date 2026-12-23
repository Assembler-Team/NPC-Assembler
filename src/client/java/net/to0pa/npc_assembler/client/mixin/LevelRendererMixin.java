package net.to0pa.npc_assembler.client.mixin;

//? if forge || neoforge {
/*import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.renderer.LevelRenderer;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Forge and NeoForge draw the player even when another entity is the camera, unless they are a spectator.
// While choosing a position in the editor, rendering treats them as one, so they are not drawn (as on Fabric).
// The other spectator check there also fits the free camera: it keeps the world visible from inside blocks.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    //? if >=26.1 {
    /^@Definition(id = "player", field = "Lnet/minecraft/client/Minecraft;player:Lnet/minecraft/client/player/LocalPlayer;")
    @Definition(id = "isSpectator", method = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z")
    @Expression("?.player.isSpectator()")
    @ModifyExpressionValue(method = {"update", "extractVisibleEntities"}, at = @At("MIXINEXTRAS:EXPRESSION"))
    ^///?} else {
    @Definition(id = "minecraft", field = "Lnet/minecraft/client/renderer/LevelRenderer;minecraft:Lnet/minecraft/client/Minecraft;")
    @Definition(id = "player", field = "Lnet/minecraft/client/Minecraft;player:Lnet/minecraft/client/player/LocalPlayer;")
    @Definition(id = "isSpectator", method = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z")
    @Expression("this.minecraft.player.isSpectator()")
    @ModifyExpressionValue(method = "renderLevel", at = @At("MIXINEXTRAS:EXPRESSION"))
    //?}
    private boolean npc_assembler$hidePlayerFromPickerCamera(boolean spectator) {
        return spectator || PositionPicker.isActive();
    }
}
*///?}
