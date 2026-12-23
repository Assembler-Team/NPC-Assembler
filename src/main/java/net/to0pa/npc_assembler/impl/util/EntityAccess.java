package net.to0pa.npc_assembler.impl.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

//? if >=1.21.6 {
/*import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
*///?}

// Entity methods whose name or parameters changed between versions.
@ApiStatus.Internal
public final class EntityAccess {
    private EntityAccess() {}

    // The entity's saved data, without its type id.
    public static CompoundTag save(Entity entity) {
        //? if >=1.21.6 {
        /*TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(output);
        return output.buildResult();
        *///?} else {
        return entity.saveWithoutId(new CompoundTag());
        //?}
    }

    public static void load(Entity entity, CompoundTag data) {
        //? if >=1.21.6 {
        /*entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.registryAccess(), data));
        *///?} else {
        entity.load(data);
        //?}
    }

    // ServerPlayer.level() itself is a ServerLevel on newer versions.
    public static ServerLevel level(ServerPlayer player) {
        //? if >=1.21.6 {
        /*return player.level();
        *///?} else {
        return player.serverLevel();
        //?}
    }

    // Places the entity without interpolating from where it was, looking straight ahead at the given yaw.
    public static void snapTo(Entity entity, Vec3 pos, float yRot) {
        snapTo(entity, pos, yRot, 0.0F);
    }

    public static void snapTo(Entity entity, Vec3 pos, float yRot, float xRot) {
        //? if >=1.21.5 {
        /*entity.snapTo(pos.x, pos.y, pos.z, yRot, xRot);
        *///?} else {
        entity.moveTo(pos.x, pos.y, pos.z, yRot, xRot);
        //?}
    }
}
