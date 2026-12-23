package net.to0pa.npc_assembler.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import net.to0pa.npc_assembler.impl.npc.CompiledNpc;

@ApiStatus.Internal
@Mixin(Entity.class)
public abstract class EntityMixin {
    // the check every entity shares, the overridable one has moved to LivingEntity
    //? if >=1.21.2 {
    /*@ModifyReturnValue(method = "isInvulnerableToBase", at = @At("RETURN"))
    *///?} else {
    @ModifyReturnValue(method = "isInvulnerableTo", at = @At("RETURN"))
    //?}
    private boolean npc_assembler$invulnerable(boolean original, DamageSource source) {
        Optional<CompiledNpc> program = NpcHolder.get((Entity) (Object) this);
        if (program.isPresent() && program.get().info().invulnerable
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return original;
    }

    // NPCs can't ride anything and nothing can ride them (players, mobs, boats, minecarts, /ride, other mods).
    // Only the server knows which entities are NPCs; riding is synced from there.
    //? if >=1.21.9 {
    /*@Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At("HEAD"), cancellable = true)
    private void npc_assembler$noRiding(Entity vehicle, boolean force, boolean sendEventAndTriggers, CallbackInfoReturnable<Boolean> cir) {
    *///?} else {
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    private void npc_assembler$noRiding(Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> cir) {
    //?}
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() && (NpcHolder.isNpc(self) || NpcHolder.isNpc(vehicle))) {
            cir.setReturnValue(false);
        }
    }
}
