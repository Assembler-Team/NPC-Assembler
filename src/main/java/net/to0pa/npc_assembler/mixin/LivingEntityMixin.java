package net.to0pa.npc_assembler.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ApiStatus.Internal
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void npc_assembler$tick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide()) {
            NpcBehavior.tickClient(self);
        } else if (NpcHolder.isNpc(self)) {
            NpcHolder.get(self).ifPresent(program -> NpcBehavior.tick(self, program.info()));
        }
    }

    @ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
    private boolean npc_assembler$isPushable(boolean original) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && NpcHolder.isNpc(self)) {
            return false;
        }
        return original;
    }
}
