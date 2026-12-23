package net.to0pa.npc_assembler.impl.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.block.LookMode;
import net.to0pa.npc_assembler.impl.block.NameDisplay;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.network.PacketDistributor;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundNpcLook;
import net.to0pa.npc_assembler.impl.server.DialogManager;
import net.to0pa.npc_assembler.impl.server.NpcWalks;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

@ApiStatus.Internal
public final class NpcBehavior {
    private static final double LOOK_RANGE = 8.0;
    private static final float HEAD_LIMIT = 75.0F;
    private static final float TURN_SPEED = 15.0F;
    private static final double HOME_DISTANCE = 1.5;
    private static final int HOME_WANDER_RADIUS = 12;
    private static final double HOME_WANDER_RETURN_DISTANCE = 6.0;
    private static final long HOME_RETRY_COOLDOWN = 200L;

    private record HomeRetry(int x, int y, int z, long until) {}

    // Client-side look modes of known NPCs (sent by the server). Weak keys forget entities that leave the world.
    private static final Map<Entity, LookMode> CLIENT_LOOK_MODES = new WeakHashMap<>();
    // Server-side: points NPCs look at for a while instead of their normal look (World blocks). Weak keys too.
    private static final Map<Entity, LookTarget> LOOK_TARGETS = new WeakHashMap<>();

    private record LookTarget(Vec3 point, long untilGameTime) {}

    // Server-side cooldown after a home position could not be reached, keyed weakly so unloaded entities are forgotten.
    private static final Map<Entity, HomeRetry> HOME_RETRIES = new WeakHashMap<>();

    private NpcBehavior() {}

    public static void apply(Entity entity, NpcInfo info) {
        release(entity);
        if (entity instanceof Mob mob) {
            mob.setNoAi(info.disableAi);
            mob.setPersistenceRequired(); // never despawn
            syncHomeRestriction(mob, info);
        }
        HOME_RETRIES.remove(entity);
        entity.setInvulnerable(info.invulnerable);
        entity.setSilent(info.silent);
        if (info.hasEquipment && entity instanceof LivingEntity living) {
            info.equipment.applyTo(living);
        }
        if (info.hasMannequin && entity instanceof Mannequin mannequin) {
            MannequinSettings.apply(mannequin, info);
        }
        applyName(entity, info);
        if (info.lookMode == LookMode.NONE && entity instanceof LivingEntity living) {
            faceFront(living);
        }
        syncLook(entity, info.lookMode);
    }

    /**
     * NPCs never ride, carry riders or have an owner: a tamed pet would sit, follow or teleport to its owner
     * (a parrot even hops onto their shoulder), and a ridden NPC would be steered or carried away by someone else.
     * Riding is also refused up front in EntityMixin; this catches entities that were tamed or mounted before
     * they became NPCs, or by other mods / commands.
     */
    private static void release(Entity npc) {
        if (npc.isPassenger()) {
            npc.stopRiding();
        }
        if (npc.isVehicle()) {
            npc.ejectPassengers();
        }
        if (npc instanceof TamableAnimal pet && (pet.isTame() || isOwned(pet))) {
            pet.setOrderedToSit(false);
            pet.setInSittingPose(false);
            //? if >=1.21 {
            pet.setTame(false, false);
            //?} else {
            /*pet.setTame(false);
             *///?}
            //? if >=1.21.5 {
            /*pet.setOwner(null);
            *///?} else {
            pet.setOwnerUUID(null);
            //?}
        }
        if (npc instanceof AbstractHorse horse && (horse.isTamed() || isOwned(horse))) {
            horse.setTamed(false);
            //? if >=1.21.5 {
            /*horse.setOwner(null);
            *///?} else {
            horse.setOwnerUUID(null);
            //?}
        }
    }

    // Also true when the owner is offline or unloaded.
    private static boolean isOwned(OwnableEntity entity) {
        //? if >=1.21.5 {
        /*return entity.getOwnerReference() != null;
        *///?} else {
        return entity.getOwnerUUID() != null;
        //?}
    }

    // The name above the entity is its vanilla custom name: hidden-but-set shows it on crosshair hover.
    private static void applyName(Entity entity, NpcInfo info) {
        if (info.nameDisplay == NameDisplay.NONE) {
            Component customName = entity.getCustomName();
            if (customName != null && Objects.equals(customName.getString(), info.name)) {
                entity.setCustomName(null);
            }
            entity.setCustomNameVisible(false);
            return;
        }
        entity.setCustomName(Component.literal(info.name));
        entity.setCustomNameVisible(info.nameDisplay == NameDisplay.ALWAYS);
    }

    private static void faceFront(LivingEntity npc) {
        if (npc instanceof ArmorStand stand) {
            stand.setHeadPose(new Rotations(0, 0, 0));
            return;
        }
        npc.setYHeadRot(npc.yBodyRot);
        npc.setXRot(0);
    }

    public static void clear(Entity entity, NpcInfo info) {
        if (entity instanceof Mob mob) {
            mob.setNoAi(false);
            if (!mob.isLeashed()) {
                mob.clearRestriction();
            }
        }
        HOME_RETRIES.remove(entity);
        entity.setInvulnerable(false);
        entity.setSilent(false);
        if (entity instanceof ArmorStand stand) {
            stand.setHeadPose(new Rotations(0, 0, 0));
        }
        Component customName = entity.getCustomName();
        if (customName != null && Objects.equals(customName.getString(), info.name)) {
            entity.setCustomName(null);
        }
        entity.setCustomNameVisible(false);
        syncLook(entity, LookMode.NONE);
    }

    private static void syncLook(Entity entity, LookMode mode) {
        if (entity.level() instanceof ServerLevel level) {
            ClientboundNpcLook packet = new ClientboundNpcLook(entity.getId(), mode);
            for (ServerPlayer player : level.players()) {
                PacketDistributor.sendToPlayer(player, packet);
            }
        }
    }

    // Sends the NPC's look mode when the player starts tracking it (the client keeps a head-only NPC's body still).
    public static void onStartTracking(Entity entity, ServerPlayer player) {
        if (NpcHolder.isNpc(entity)) {
            NpcHolder.get(entity).ifPresent(program ->
                    PacketDistributor.sendToPlayer(player, new ClientboundNpcLook(entity.getId(), program.info().lookMode)));
        }
    }

    public static void setClientLookMode(Entity entity, LookMode mode) {
        CLIENT_LOOK_MODES.put(entity, mode);
    }

    // Every client tick: keeps head-only NPCs' bodies pointing where the server says.
    public static void tickClient(LivingEntity entity) {
        if (CLIENT_LOOK_MODES.get(entity) == LookMode.HEAD) {
            holdBody(entity);
        }
    }

    // Undoes vanilla's body turning so the body stays on the entity's yaw.
    private static void holdBody(LivingEntity npc) {
        npc.yBodyRot = npc.getYRot();
        npc.yBodyRotO = npc.yRotO;
    }

    /**
     * Turns the NPC towards {@code point} right away and keeps it looking there for {@code ticks} ticks,
     * whatever its look mode, then its normal look takes over again.
     */
    public static void lookAt(Entity npc, Vec3 point, int ticks) {
        face(npc, point);
        LOOK_TARGETS.put(npc, new LookTarget(point, npc.level().getGameTime() + ticks));
    }

    public static void stopLookingAt(Entity npc) {
        LOOK_TARGETS.remove(npc);
    }

    // Turns the whole NPC (body and head) to the point.
    private static void face(Entity npc, Vec3 point) {
        double dx = point.x - npc.getX();
        double dz = point.z - npc.getZ();
        double dy = point.y - npc.getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        if (npc instanceof ArmorStand stand) {
            stand.setYBodyRot(yaw);
            stand.setHeadPose(new Rotations(pitch, 0, 0));
            return;
        }
        if (npc instanceof LivingEntity living) {
            living.setYBodyRot(yaw);
        }
        npc.setXRot(pitch);
    }

    // Keeps vanilla's built-in home restriction aligned with the NPC's home so wandering AI strolls around it.
    private static void syncHomeRestriction(Mob mob, NpcInfo info) {
        if (mob.isLeashed()) {
            return;
        }
        if (info.hasHome && info.returnHome && !info.disableAi) {
            BlockPos center = mob.getRestrictCenter();
            if (!mob.hasRestriction() || mob.getRestrictRadius() != HOME_WANDER_RADIUS
                    || center.getX() != info.homeX || center.getY() != info.homeY || center.getZ() != info.homeZ) {
                mob.restrictTo(new BlockPos(info.homeX, info.homeY, info.homeZ), HOME_WANDER_RADIUS);
            }
        } else if (mob.hasRestriction()) {
            mob.clearRestriction();
        }
    }

    private static boolean isHomeRetryCoolingDown(Entity npc, NpcInfo info) {
        HomeRetry retry = HOME_RETRIES.get(npc);
        if (retry == null) {
            return false;
        }
        if (retry.x != info.homeX || retry.y != info.homeY || retry.z != info.homeZ
                || npc.level().getGameTime() >= retry.until) {
            HOME_RETRIES.remove(npc);
            return false;
        }
        return true;
    }

    private static void recordHomeRetry(Entity npc, NpcInfo info) {
        HOME_RETRIES.put(npc, new HomeRetry(info.homeX, info.homeY, info.homeZ,
                npc.level().getGameTime() + HOME_RETRY_COOLDOWN));
    }

    private static boolean needsReturnHome(LivingEntity npc, NpcInfo info) {
        if (npc instanceof Mob mob && mob.isLeashed()) {
            return false;
        }
        if (!info.disableAi && npc instanceof Mob mob) {
            // Wandering mobs roam freely inside their vanilla restriction radius and only walk back if outside it.
            return mob.hasRestriction() && !mob.isWithinRestriction();
        }
        return npc.position().distanceToSqr(info.homeX + 0.5, info.homeY, info.homeZ + 0.5)
                > HOME_DISTANCE * HOME_DISTANCE;
    }

    public static void tick(LivingEntity npc, NpcInfo info) {
        release(npc);
        if (NpcWalks.isWalking(npc)) {
            return; // faces where it walks
        }
        if (npc instanceof Mob mob) {
            if (info.disableAi && !mob.isNoAi()) {
                // e.g. reloaded in the middle of a walk, when No AI was temporarily off
                mob.setNoAi(true);
            }
            syncHomeRestriction(mob, info);
        }
        LookTarget lookTarget = LOOK_TARGETS.get(npc);
        if (lookTarget != null) {
            if (npc.level().getGameTime() < lookTarget.untilGameTime()) {
                face(npc, lookTarget.point());
                return;
            }
            LOOK_TARGETS.remove(npc);
        }
        if (info.hasHome && info.returnHome && npc.tickCount % 40 == 0 && DialogManager.talkingTo(npc).isEmpty()
                && needsReturnHome(npc, info) && !isHomeRetryCoolingDown(npc, info)) {
            double arrivalRadius = !info.disableAi && npc instanceof Mob ? HOME_WANDER_RETURN_DISTANCE : 0.0;
            NpcWalks.returnHome(npc, new BlockPos(info.homeX, info.homeY, info.homeZ), arrivalRadius,
                    () -> recordHomeRetry(npc, info));
            if (NpcWalks.isWalking(npc)) {
                return;
            }
        }
        Player target = DialogManager.talkingTo(npc).orElseGet(() -> npc.level().getNearestPlayer(npc, LOOK_RANGE));
        LookMode mode = info.lookMode;
        if (mode == LookMode.HEAD) {
            holdBody(npc);
        }
        if (mode == LookMode.NONE || target == null || target == npc) {
            return;
        }
        double dx = target.getX() - npc.getX();
        double dz = target.getZ() - npc.getZ();
        double dy = target.getEyeY() - npc.getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        pitch = Mth.clamp(pitch, -40.0F, 40.0F);

        float body = npc instanceof ArmorStand ? npc.getYRot() : npc.yBodyRot;
        if (mode == LookMode.FULL) {
            body = Mth.approachDegrees(body, yaw, TURN_SPEED);
            npc.setYRot(body);
            npc.setYBodyRot(body);
        }
        float relative = Mth.clamp(Mth.wrapDegrees(yaw - body), -HEAD_LIMIT, HEAD_LIMIT);

        if (npc instanceof ArmorStand stand) {
            // armor stands do not use the head rotation, they have a head pose instead
            Rotations old = stand.getHeadPose();
            //~ if >=1.21.5 'getX()' -> 'x()'
            float x = Mth.approachDegrees(old.getX(), pitch, TURN_SPEED);
            //~ if >=1.21.5 'getY()' -> 'y()'
            float y = Mth.approachDegrees(old.getY(), relative, TURN_SPEED);
            stand.setHeadPose(new Rotations(x, y, 0));
            return;
        }
        float head = Mth.approachDegrees(npc.getYHeadRot(), body + relative, TURN_SPEED * 2);
        npc.setYHeadRot(head);
        npc.setXRot(Mth.approachDegrees(npc.getXRot(), pitch, TURN_SPEED));
    }
}
