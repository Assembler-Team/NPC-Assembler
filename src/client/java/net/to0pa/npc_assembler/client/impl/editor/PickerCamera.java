package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

//? if >=26.1 {
/*import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
*///?} else {
import net.minecraft.nbt.CompoundTag;
//?}

/**
 * The free camera of {@link PositionPicker}: a client only entity that is never added to the level, so it is
 * never ticked, drawn, saved or sent anywhere. It borrows the marker's entity type because every entity needs one.
 * <p>
 * Not being a player or a living entity, vanilla draws no block outline or HUD bars for it.
 */
@ApiStatus.Internal
final class PickerCamera extends Entity {
    // a standing player's, so the view doesn't jump when the camera takes over
    private static final float EYE_HEIGHT = 1.62F;

    PickerCamera(ClientLevel level, LocalPlayer player) {
        super(EntityType.MARKER, level);
        //? if >=1.21 {
        refreshDimensions(); // the constructor took the eye height from the entity type
        //?}
        setPos(player.getX(), player.getEyeY() - EYE_HEIGHT, player.getZ());
        setYRot(player.getYRot());
        setXRot(player.getXRot());
        yRotO = getYRot();
        xRotO = getXRot();
        rememberPosition();
    }

    // The level doesn't tick this entity, so the position it is drawn interpolated from is kept by hand.
    void rememberPosition() {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
    }

    void fly(Vec3 step) {
        setPos(position().add(step));
    }

    //? if >=1.21 {
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(0, 0).withEyeHeight(EYE_HEIGHT);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    //?} else {
    /*@Override
    protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
        return EYE_HEIGHT;
    }

    @Override
    protected void defineSynchedData() {}
    *///?}

    //? if >=26.1 {
    /*@Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
    *///?} else {
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
    //?}
}
