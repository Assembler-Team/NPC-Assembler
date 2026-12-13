package net.to0pa.npc_assembler.client.mixin;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.player.Input;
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
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void npc_assembler$blockInput(CallbackInfo ci) {
        // while choosing a position in the editor the keys fly the camera, so the player must not react to them
        boolean picking = PositionPicker.isActive();
        if (!picking && !ClientDialog.isActive()) {
            return;
        }
        Input input = (Input) (Object) this;
        input.shiftKeyDown = false;
        if (picking || ClientDialog.shouldFreeze()) {
            input.jumping = false;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.forwardImpulse = 0.0F;
            input.leftImpulse = 0.0F;
        }
    }
}
