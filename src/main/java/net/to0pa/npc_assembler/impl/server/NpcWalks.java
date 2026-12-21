package net.to0pa.npc_assembler.impl.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.to0pa.npc_assembler.mixin.MobAccessor;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.*;

@ApiStatus.Internal
public final class NpcWalks {
    public static final double FOLLOW_RADIUS = 4.0;
    private static final double FOLLOW_PULL = 2.0;
    private static final double FOLLOW_TELEPORT = FOLLOW_RADIUS + 0.5;
    private static final double SPEED = 0.6;
    private static final double VILLAGER_SPEED = 0.5;
    private static final double SLIDE_SPEED = 0.16;
    private static final double LONG_RANGE_DISTANCE = 12.0;
    private static final int STUCK_TICKS = 60;
    private static final int MAX_STALLED_REPATHS = 2;
    // Final approach: once in the target block, slide to its bottom-centre and wait to stand on the ground.
    private static final double CENTER_TOLERANCE = 0.02;
    private static final double MIN_SETTLE_SPEED = 0.06;
    private static final double MAX_SETTLE_SPEED = 0.3;
    private static final int SETTLE_TICKS = 60;

    private static final class Walk {
        final Entity npc;
        final BlockPos target;
        final Vec3 targetPos;
        @Nullable final UUID follower;
        final boolean restoreNoAi;
        final boolean restoreRestriction;
        @Nullable final BlockPos restrictCenter;
        final int restrictRadius;
        final double speed;
        final double arrivalRadius;
        @Nullable final Runnable onUnreachable;
        final Deque<Vec3> trail = new ArrayDeque<>();
        double bestDistance = Double.MAX_VALUE;
        Vec3 lastPos;
        Vec3 lastRepathPos;
        Vec3 velocity = Vec3.ZERO;
        int farTicks;
        int stuck;
        int stalledRepaths;
        boolean unreachable;
        boolean settling;
        double settleSpeed;
        int settleTicks;

        Walk(Entity npc, BlockPos target, @Nullable UUID follower, boolean restoreNoAi,
                boolean restoreRestriction, @Nullable BlockPos restrictCenter, int restrictRadius,
                double speed, double arrivalRadius, @Nullable Runnable onUnreachable) {
            this.speed = speed;
            this.npc = npc;
            this.target = target;
            this.targetPos = Vec3.atBottomCenterOf(target);
            this.follower = follower;
            this.restoreNoAi = restoreNoAi;
            this.restoreRestriction = restoreRestriction;
            this.restrictCenter = restrictCenter;
            this.restrictRadius = restrictRadius;
            this.arrivalRadius = arrivalRadius;
            this.onUnreachable = onUnreachable;
        }
    }

    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    private NpcWalks() {}

    public static void start(Entity npc, BlockPos target, @Nullable ServerPlayer follower, double speed) {
        begin(npc, target, follower, speed, 0.0, null);
    }

    public static void returnHome(Entity npc, BlockPos home, double arrivalRadius, Runnable onUnreachable) {
        Objects.requireNonNull(onUnreachable, "onUnreachable");

        begin(npc, home, null, 1.0, arrivalRadius, onUnreachable);
    }

    private static void begin(Entity npc, BlockPos target, @Nullable ServerPlayer follower,
            double speed, double arrivalRadius, @Nullable Runnable onUnreachable) {
        Walk old = WALKS.remove(npc.getUUID());
        boolean noAi = old != null ? old.restoreNoAi : npc instanceof Mob mob && mob.isNoAi();
        boolean restoreRestriction = old != null
                ? old.restoreRestriction
                : npc instanceof Mob mob && !mob.isLeashed() && mob.hasRestriction();
        BlockPos restrictCenter = old != null
                ? old.restrictCenter
                : restoreRestriction && npc instanceof Mob mob ? mob.getRestrictCenter() : null;
        int restrictRadius = old != null
                ? old.restrictRadius
                : restoreRestriction && npc instanceof Mob mob ? Math.round(mob.getRestrictRadius()) : -1;

        Walk walk = new Walk(npc, target, follower == null ? null : follower.getUUID(), noAi,
                restoreRestriction, restrictCenter, restrictRadius, speed, arrivalRadius, onUnreachable);
        Vec3 pos = npc.position();
        walk.trail.push(pos);
        walk.lastPos = pos;
        walk.lastRepathPos = pos;
        if (hasArrived(walk)) {
            if (old != null) {
                stop(old);
            }
            return;
        }
        if (npc instanceof Mob mob) {
            // Clear any home restriction while walking so long-range Walk blocks can step outside it.
            if (!mob.isLeashed() && mob.hasRestriction()) {
                mob.clearRestriction();
            }
            mob.getNavigation().stop();
            if (walk.arrivalRadius <= 0.0 && isNearTarget(walk, 0.65)) {
                beginSettle(walk, mob); // already in the target block: only the slide to its centre is left
            } else if (!isMidairGroundMob(mob) && !startPath(mob, walk)) {
                if (old != null) {
                    stop(old);
                } else if (restoreRestriction && !mob.isLeashed()) {
                    mob.restrictTo(restrictCenter, restrictRadius);
                }
                if (onUnreachable != null) {
                    onUnreachable.run();
                }
                return;
            }
            mob.setNoAi(false);
            pauseOwnAi(mob);
        }
        WALKS.put(npc.getUUID(), walk);
    }

    // Teleports the NPC to the middle of target. With follower, puts the player 1.5 blocks away on the side they came from.
    public static void teleport(Entity npc, BlockPos target, @Nullable ServerPlayer follower) {
        teleport(npc, Vec3.atBottomCenterOf(target), follower);
    }

    public static void teleport(Entity npc, Vec3 to, @Nullable ServerPlayer follower) {
        Walk old = WALKS.remove(npc.getUUID());
        if (old != null) {
            stop(old);
        }
        npc.teleportTo(to.x, to.y, to.z);
        npc.setDeltaMovement(Vec3.ZERO);
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (follower != null && follower.level() == npc.level()) {
            Vec3 away = new Vec3(follower.getX() - to.x, 0, follower.getZ() - to.z);
            away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
            Vec3 spot = to.add(away.scale(1.5));
            follower.teleportTo(spot.x, to.y, spot.z);
        }
    }

    public static boolean isWalking(Entity npc) {
        return !WALKS.isEmpty() && WALKS.containsKey(npc.getUUID());
    }

    public static void tick(MinecraftServer server) {
        if (WALKS.isEmpty()) {
            return;
        }
        Iterator<Walk> it = WALKS.values().iterator();
        while (it.hasNext()) {
            Walk walk = it.next();
            if (walk.npc.isRemoved() || step(walk)) {
                stop(walk);
                it.remove();
                if (walk.unreachable && walk.onUnreachable != null && !walk.npc.isRemoved()) {
                    walk.onUnreachable.run();
                }
            } else if (walk.follower != null) {
                ServerPlayer player = server.getPlayerList().getPlayer(walk.follower);
                if (player != null && player.isAlive() && player.level() == walk.npc.level()) {
                    follow(walk, player);
                }
            }
        }
    }

    private static final Goal.Flag[] CONTROL_FLAGS = {Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.TARGET, Goal.Flag.JUMP};

    // Pauses the mob's own move/look/target goals during the walk, so it doesn't attack or wander off.
    private static void pauseOwnAi(Mob mob) {
        for (GoalSelector selector : ownSelectors(mob)) {
            for (Goal.Flag flag : CONTROL_FLAGS) {
                selector.disableControlFlag(flag);
            }
        }
        forgetTarget(mob);
    }

    private static void resumeOwnAi(Mob mob) {
        for (GoalSelector selector : ownSelectors(mob)) {
            for (Goal.Flag flag : CONTROL_FLAGS) {
                selector.enableControlFlag(flag);
            }
        }
        forgetTarget(mob);
    }

    private static GoalSelector[] ownSelectors(Mob mob) {
        return new GoalSelector[]{((MobAccessor) mob).npc_assembler$goals(), ((MobAccessor) mob).npc_assembler$targets()};
    }

    // Scales path speed so every mob walks like a villager at the same block speed.
    private static double pathSpeed(Mob mob, double speed) {
        double own = mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
        return SPEED * speed * Mth.clamp(VILLAGER_SPEED / Math.max(own, 0.01), 0.25, 4.0);
    }

    private static void forgetTarget(Mob mob) {
        mob.setTarget(null);
        if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET); // brain mobs (piglins, hoglins...)
        }
    }

    private static boolean hasArrived(Walk walk) {
        Vec3 pos = walk.npc.position();
        if (walk.arrivalRadius > 0.0) {
            return pos.distanceToSqr(walk.targetPos) <= walk.arrivalRadius * walk.arrivalRadius;
        }
        double flat = Math.hypot(walk.targetPos.x - pos.x, walk.targetPos.z - pos.z);
        double dy = Math.abs(walk.targetPos.y - pos.y);
        return flat <= CENTER_TOLERANCE && dy < 0.5 && isGrounded(walk.npc);
    }

    // Inside the target block (roughly): close enough to finish with a straight slide to its centre.
    private static boolean isNearTarget(Walk walk, double flatRange) {
        Vec3 pos = walk.npc.position();
        double flat = Math.hypot(walk.targetPos.x - pos.x, walk.targetPos.z - pos.z);
        double dy = Math.abs(walk.targetPos.y - pos.y);
        return flat < flatRange && dy < 1.0;
    }

    // Standing on something (or an entity that doesn't fall), so the walk can end without leaving it in mid-air.
    private static boolean isGrounded(Entity npc) {
        return npc.onGround() || npc.isNoGravity() || npc.isInWater() || npc.isInLava() || npc.isPassenger()
                || (npc instanceof Mob mob && !(mob.getNavigation() instanceof GroundPathNavigation));
    }

    private static void beginSettle(Walk walk, Mob mob) {
        walk.settling = true;
        walk.settleTicks = 0;
        walk.settleSpeed = Mth.clamp(walk.velocity.length(), MIN_SETTLE_SPEED, MAX_SETTLE_SPEED);
        mob.getNavigation().stop();
        if (mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        }
    }

    // Slides the mob to the exact bottom-centre of the target and ends the walk only once it stands there.
    private static boolean settle(Walk walk, Mob mob) {
        // brain mobs (villagers...) may pick a new walk target of their own: keep them still
        if (!mob.getNavigation().isDone()) {
            mob.getNavigation().stop();
        }
        if (mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        mob.setZza(0.0F);
        mob.setXxa(0.0F);
        Vec3 pos = mob.position();
        double dx = walk.targetPos.x - pos.x;
        double dz = walk.targetPos.z - pos.z;
        double flat = Math.hypot(dx, dz);
        Vec3 motion = mob.getDeltaMovement();
        mob.setDeltaMovement(0.0, motion.y, 0.0);
        if (flat > CENTER_TOLERANCE) {
            double move = Math.min(walk.settleSpeed, flat);
            mob.move(MoverType.SELF, new Vec3(dx / flat * move, 0.0, dz / flat * move));
            float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
            pos = mob.position();
            flat = Math.hypot(walk.targetPos.x - pos.x, walk.targetPos.z - pos.z);
        }
        if (flat <= CENTER_TOLERANCE && isGrounded(mob)) {
            return true;
        }
        // Something in the way (a wall, a fence) or a long fall: give up after a while, wherever it stands.
        return ++walk.settleTicks > SETTLE_TICKS && isGrounded(mob);
    }

    private static boolean isMidairGroundMob(Mob mob) {
        return mob.getNavigation() instanceof GroundPathNavigation
                && !mob.onGround() && !mob.isInWater() && !mob.isInLava() && !mob.isPassenger();
    }

    private static boolean startPath(Mob mob, Walk walk) {
        Optional<Path> candidate = findAdvancingPath(mob, walk);
        if (candidate.isEmpty()) {
            return false;
        }
        Path path = candidate.get();
        double navSpeed = pathSpeed(mob, walk.speed);
        if (!mob.getNavigation().moveTo(path, navSpeed)) {
            return false;
        }
        syncBrainWalkTarget(mob, path, navSpeed);
        return true;
    }

    private static void syncBrainWalkTarget(Mob mob, Path path, double navSpeed) {
        if (!mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            return;
        }
        Node end = path.getEndNode();
        if (end != null) {
            // Point brain mobs (villagers...) at the reachable path end so MoveToTargetSink cooperates.
            mob.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(end.asBlockPos(), (float) navSpeed, 0));
        }
    }

    private static Optional<Path> findAdvancingPath(Mob mob, Walk walk) {
        PathNavigation navigation = mob.getNavigation();
        Path direct = navigation.createPath(walk.target, 0);
        if (direct != null && direct.getNodeCount() > 0) {
            if (direct.canReach()) {
                return Optional.of(direct);
            }
            Node end = direct.getEndNode();
            if (end != null && end.asBlockPos().distSqr(walk.target) < mob.blockPosition().distSqr(walk.target)) {
                return Optional.of(direct);
            }
        }
        // Beyond the mob's follow range, step toward the target copying vanilla's MoveToTargetSink.
        double currentDist = mob.position().distanceTo(walk.targetPos);
        if (mob instanceof PathfinderMob pathfinder && currentDist > LONG_RANGE_DISTANCE) {
            Vec3 toward = DefaultRandomPos.getPosTowards(pathfinder, 10, 7, walk.targetPos, Math.PI / 2);
            if (toward != null && toward.distanceTo(walk.targetPos) < currentDist - 2.0) {
                Path step = navigation.createPath(toward.x, toward.y, toward.z, 0);
                if (step != null && step.getNodeCount() > 0 && step.canReach()) {
                    return Optional.of(step);
                }
            }
        }
        return Optional.empty();
    }

    private static boolean step(Walk walk) {
        Entity npc = walk.npc;
        Vec3 pos = npc.position();
        walk.velocity = new Vec3(pos.x - walk.lastPos.x, 0, pos.z - walk.lastPos.z);
        walk.lastPos = pos;
        if (pos.distanceToSqr(walk.trail.peek()) > 0.25) {
            walk.trail.push(pos);
            while (walk.trail.size() > 64) {
                walk.trail.removeLast();
            }
        }
        if (npc instanceof Mob mob) {
            return stepMob(walk, mob);
        }
        return stepOther(walk);
    }

    private static boolean stepMob(Walk walk, Mob mob) {
        forgetTarget(mob);
        if (walk.settling) {
            return settle(walk, mob);
        }
        if (walk.arrivalRadius > 0.0) {
            if (hasArrived(walk)) {
                return true;
            }
        } else if (isNearTarget(walk, 0.65)) {
            beginSettle(walk, mob);
            return settle(walk, mob);
        }
        PathNavigation navigation = mob.getNavigation();
        Path current = navigation.getPath();
        // Fast walks can overshoot vanilla's small waypoint box on the final node of a reachable path.
        if (current != null && current.canReach() && current.getNextNodeIndex() >= current.getNodeCount() - 1
                && isNearTarget(walk, Math.max(0.6, walk.velocity.length() + 0.25))) {
            if (walk.arrivalRadius > 0.0) {
                return true;
            }
            beginSettle(walk, mob);
            return settle(walk, mob);
        }
        if (!navigation.isDone()) {
            if (current != null && mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)
                    && !mob.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
                syncBrainWalkTarget(mob, current, pathSpeed(mob, walk.speed));
            }
            walk.stuck = 0;
            return false;
        }
        if (navigation.isStuck()) {
            walk.unreachable = true;
            return true;
        }
        if (isMidairGroundMob(mob)) {
            if (++walk.stuck > STUCK_TICKS) {
                walk.unreachable = true;
                return true;
            }
            return false;
        }
        Vec3 pos = mob.position();
        if (pos.distanceToSqr(walk.lastRepathPos) < 0.25) {
            if (++walk.stalledRepaths >= MAX_STALLED_REPATHS) {
                walk.unreachable = true;
                return true;
            }
        } else {
            walk.stalledRepaths = 0;
            walk.lastRepathPos = pos;
        }
        if (!startPath(mob, walk)) {
            walk.unreachable = true;
            return true;
        }
        walk.stuck = 0;
        return false;
    }

    private static boolean stepOther(Walk walk) {
        Entity npc = walk.npc;
        Vec3 pos = npc.position();
        double dx = walk.targetPos.x - pos.x;
        double dz = walk.targetPos.z - pos.z;
        double flat = Math.hypot(dx, dz);
        double dy = Math.abs(walk.targetPos.y - pos.y);
        double stopDist = walk.arrivalRadius > 0.0 ? walk.arrivalRadius : CENTER_TOLERANCE;
        // Entities moved by hand here (no AI physics) don't fall, so only AI-driven ones wait to land.
        boolean landed = !(npc instanceof LivingEntity living && living.isEffectiveAi()) || isGrounded(npc);
        if (flat <= stopDist && dy < 1.5 && landed) {
            return true;
        }
        double distance = pos.distanceTo(walk.targetPos);
        if (distance < walk.bestDistance - 0.25) {
            walk.bestDistance = distance;
            walk.stuck = 0;
        } else if (++walk.stuck > STUCK_TICKS) {
            walk.unreachable = true;
            return true;
        }
        if (flat <= CENTER_TOLERANCE) {
            // centred, waiting to land
            if (npc instanceof LivingEntity living && living.isEffectiveAi()) {
                living.setDeltaMovement(0.0, living.getDeltaMovement().y, 0.0);
            }
            return false;
        }
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
        double move = Math.min(SLIDE_SPEED * walk.speed, flat);
        double vx = dx / flat * move;
        double vz = dz / flat * move;
        if (npc instanceof LivingEntity living && living.isEffectiveAi()) {
            double vy = living.getDeltaMovement().y;
            if (living.horizontalCollision && living.onGround()) {
                vy = 0.42; // jump up a 1-block step
            } else if (living.isInWater() && walk.targetPos.y > pos.y) {
                vy = Math.max(vy, 0.08);
            }
            living.setDeltaMovement(vx, vy, vz);
        } else {
            double vy = npc.isNoGravity() ? Mth.clamp(walk.targetPos.y - pos.y, -move, move) : 0.0;
            npc.move(MoverType.SELF, new Vec3(vx, vy, vz));
        }
        return false;
    }

    // Pulls the player along at the NPC's speed (plus catch-up with distance). Only a stuck player is put back on the path.
    private static void follow(Walk walk, ServerPlayer player) {
        Vec3 npcPos = walk.npc.position();
        double distance = player.position().distanceTo(npcPos);
        walk.farTicks = distance > FOLLOW_TELEPORT ? walk.farTicks + 1 : 0;
        if (walk.farTicks > 10) {
            walk.farTicks = 0;
            // the NPC's own path is free of obstacles: put the player on it, a little behind the NPC
            Vec3 spot = walk.trail.peekLast();
            for (Vec3 point : walk.trail) {
                spot = point;
                if (point.distanceTo(npcPos) >= FOLLOW_PULL) {
                    break;
                }
            }
            if (spot != null) {
                player.connection.teleport(spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
            }
        } else if (distance > FOLLOW_PULL) {
            // aim a little ahead of the NPC, since the player's position reaches the server late
            Vec3 aim = npcPos.add(walk.velocity.scale(2));
            Vec3 dir = new Vec3(aim.x - player.getX(), 0, aim.z - player.getZ()).normalize();
            double npcSpeed = walk.velocity.length();
            double speed = Math.min(2.0, npcSpeed * 1.1 + (distance - FOLLOW_PULL) * 0.5);
            double vy = player.getDeltaMovement().y;
            if (player.horizontalCollision && player.onGround()) {
                vy = 0.42; // jump up a block in the way
            }
            player.setDeltaMovement(dir.x * speed, vy, dir.z * speed);
            player.hurtMarked = true;
        }
    }

    private static void stop(Walk walk) {
        if (walk.npc instanceof Mob mob && !mob.isRemoved()) {
            mob.getNavigation().stop();
            if (mob.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
                mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            }
            if (walk.restoreRestriction && walk.restrictCenter != null && !mob.isLeashed()) {
                mob.restrictTo(walk.restrictCenter, walk.restrictRadius);
            }
            resumeOwnAi(mob);
            mob.setNoAi(walk.restoreNoAi);
            mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        } else if (!walk.npc.isRemoved()) {
            walk.npc.setDeltaMovement(0, walk.npc.getDeltaMovement().y, 0);
        }
    }

    public static void clear() {
        for (Walk walk : WALKS.values()) {
            stop(walk);
        }
        WALKS.clear();
    }
}
