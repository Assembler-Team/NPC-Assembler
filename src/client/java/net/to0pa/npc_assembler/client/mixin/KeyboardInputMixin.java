package net.to0pa.npc_assembler.client.mixin;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
//? if >=1.21.2 {
/*import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
*///?} else {
import net.minecraft.client.player.Input;
//?}
import net.minecraft.client.player.KeyboardInput;
import net.to0pa.npc_assembler.client.impl.dialog.ClientDialog;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// While a dialog is open, sneak is swallowed; jump and movement stop only when the NPC freezes the player.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(KeyboardInput.class)
//~ if >=1.21.2 ' extends Input ' -> ' extends ClientInput '
abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void npc_assembler$blockInput(CallbackInfo ci) {
        // while choosing a position in the editor the keys fly the camera, so the player must not react to them
        boolean picking = PositionPicker.isActive();
        if (!picking && !ClientDialog.isActive()) {
            return;
        }
        //? if >=1.21.2 {
        /*if (picking || ClientDialog.shouldFreeze()) {
            keyPresses = new Input(false, false, false, false, false, false, keyPresses.sprint());
            moveVector = Vec2.ZERO;
        } else {
            keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(),
                    keyPresses.jump(), false, keyPresses.sprint());
        }
        *///?} else {
        shiftKeyDown = false;
        if (picking || ClientDialog.shouldFreeze()) {
            jumping = false;
            up = false;
            down = false;
            left = false;
            right = false;
            forwardImpulse = 0.0F;
            leftImpulse = 0.0F;
        }
        //?}
    }
}
