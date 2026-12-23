package net.to0pa.npc_assembler.client.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
//? if >=1.21.9 {
/*import net.minecraft.client.input.KeyEvent;
*///?}
import net.to0pa.npc_assembler.client.ClientHooks;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Escape leaves the dialog early when allowed, instead of opening the pause menu (Minecraft.pauseGame is skipped).
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Definition(id = "minecraft", field = "Lnet/minecraft/client/KeyboardHandler;minecraft:Lnet/minecraft/client/Minecraft;")
    @Definition(id = "pauseGame", method = "Lnet/minecraft/client/Minecraft;pauseGame(Z)V")
    @Expression("this.minecraft.pauseGame(?)")
    @WrapWithCondition(method = "keyPress", at = @At("MIXINEXTRAS:EXPRESSION"))
    //? if >=1.21.9 {
    /*private boolean npc_assembler$noPauseMenuOnDialogExit(Minecraft minecraft, boolean showPauseMenu, long window, int action, KeyEvent event) {
        return !ClientHooks.onRawKeyPress(event.key(), action);
    *///?} else {
    private boolean npc_assembler$noPauseMenuOnDialogExit(Minecraft minecraft, boolean showPauseMenu, long window, int key, int scancode, int action, int modifiers) {
        return !ClientHooks.onRawKeyPress(key, action);
    //?}
    }
}
