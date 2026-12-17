package net.to0pa.npc_assembler.client.mixin;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.to0pa.npc_assembler.client.impl.editor.VanillaTooltip;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Every tooltip of the ImGui screens (ours and mod_assembler's own: icon buttons, item slots...) goes through
// mod_assembler's Tooltips, so they all get Minecraft's tooltip look here.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(targets = "com.macuguita.mod_assembler.client.impl.widget.Tooltips", remap = false)
abstract class TooltipsMixin {
    @Inject(method = "begin", at = @At(value = "INVOKE", target = "Limgui/ImGui;beginTooltip()V"), remap = false)
    private static void npc_assembler$beforeBegin(CallbackInfo ci) {
        VanillaTooltip.beforeBegin();
    }

    @Inject(method = "begin", at = @At("TAIL"), remap = false)
    private static void npc_assembler$afterBegin(CallbackInfo ci) {
        VanillaTooltip.afterBegin();
    }

    @Inject(method = "end", at = @At("HEAD"), remap = false)
    private static void npc_assembler$beforeEnd(CallbackInfo ci) {
        VanillaTooltip.beforeEnd();
    }
}
