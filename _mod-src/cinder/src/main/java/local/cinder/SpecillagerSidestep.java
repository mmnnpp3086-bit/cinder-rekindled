package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** While he is angry he knows when a player has him in view, scoped or not, and keeps stepping out of that line, left and right at random. */
final class SpecillagerSidestep {
    private static final double RANGE = 128;
    /** How far beside him a look still counts: blocks, or this share of the distance. */
    private static final double BESIDE = 1.5, BESIDE_SHARE = 0.05;
    /** Keeps going this long after the look has left him. */
    private static final int LINGER = 12;
    /** Share of his speed attribute, about as fast as he runs. */
    private static final double SPEED = 0.332;
    /** How far ahead he looks for walls and drops, enough to stop in time. */
    private static final double AHEAD = 0.6;

    private final SpecillagerEntity mob;
    private Player watcher;
    private int alert, change, side = 1;

    SpecillagerSidestep(SpecillagerEntity mob) {
        this.mob = mob;
    }

    /** Once per tick from the entity. */
    void watch() {
        if (mob.getTarget() == null) {
            alert = 0;
            watcher = null;
            return;
        }
        if (alert > 0) alert--;
        Player nearest = null;
        for (Player player : mob.level().players()) {
            if (!mob.canAttack(player) || player.isSpectator() || !looksAt(player)) continue;
            if (nearest == null || player.distanceToSqr(mob) < nearest.distanceToSqr(mob)) nearest = player;
        }
        if (nearest == null) return;
        watcher = nearest;
        alert = LINGER;
    }

    private boolean looksAt(Player player) {
        Vec3 to = mob.getBoundingBox().getCenter().subtract(player.getEyePosition());
        double distance = to.length();
        if (distance > RANGE) return false;
        Vec3 view = player.getViewVector(1);
        double along = to.dot(view);
        if (along <= 0) return false;
        double beside = Math.max(BESIDE, distance * BESIDE_SHARE);
        return to.subtract(view.scale(along)).lengthSqr() < beside * beside && player.hasLineOfSight(mob);
    }

    /**
     * Steps aside if somebody watches him. Closes in or backs off at the same time.
     *
     * @param min backs away from the target below this distance
     * @param max comes closer above this distance
     * @return false if nobody watches or there is no room, then he moves as usual
     */
    boolean tick(LivingEntity target, double min, double max) {
        if (alert <= 0 || watcher == null || target == null || mob.isPassenger() || !(mob.getMoveControl() instanceof Moves moves)) return false;
        Vec3 line = flat(mob.position().subtract(watcher.position()));
        if (line == Vec3.ZERO) return false;
        if (--change <= 0) {
            change = steps();
            if (mob.getRandom().nextInt(4) != 0) side = -side;
        }
        Vec3 step = line.yRot((float) Math.PI / 2);
        if (!free(step.scale(side))) {
            side = -side;
            if (!free(step.scale(side))) return false;
            change = steps();
        }
        step = step.scale(side);
        double distance = mob.distanceTo(target);
        Vec3 away = flat(mob.position().subtract(target.position()));
        Vec3 both = flat(step.add(away.scale(distance < min ? 0.6 : distance > max ? -0.5 : 0)));
        if (both != Vec3.ZERO && free(both)) step = both;
        mob.getNavigation().stop();
        mob.lookAt(target, 40, 40);
        moves.sidestep(step);
        return true;
    }

    /** Walks backwards, facing the target, and drifts to one side. False if something is in the way. */
    boolean back(LivingEntity target) {
        if (mob.isPassenger() || !(mob.getMoveControl() instanceof Moves moves)) return false;
        Vec3 away = flat(mob.position().subtract(target.position()));
        if (away == Vec3.ZERO) return false;
        Vec3 aside = away.yRot((float) Math.PI / 2).scale(0.35);
        for (int i = 0; i < 2; i++, side = -side) {
            Vec3 step = flat(away.add(aside.scale(side)));
            if (!free(step)) continue;
            mob.getNavigation().stop();
            mob.lookAt(target, 40, 40);
            moves.sidestep(step);
            return true;
        }
        return false;
    }

    private int steps() {
        return 8 + mob.getRandom().nextInt(11);
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z).normalize();
    }

    /** No wall higher than a block, no drop, no liquid and nothing that hurts there. */
    private boolean free(Vec3 direction) {
        Level level = mob.level();
        AABB there = mob.getBoundingBox().move(direction.scale(AHEAD));
        BlockPos feet = BlockPos.containing(there.getCenter().x, there.minY + 0.1, there.getCenter().z);
        for (int y = -1; y <= 1; y++) {
            PathType type = WalkNodeEvaluator.getPathTypeStatic(mob, feet.above(y));
            if (type == PathType.DAMAGE_FIRE || type == PathType.DAMAGE_OTHER || type == PathType.DAMAGE_CAUTIOUS || type == PathType.POWDER_SNOW) return false;
        }
        return (level.noCollision(mob, there) || level.noCollision(mob, there.move(0, 1, 0)))
                && !level.noCollision(mob, there.move(0, -1.5, 0))
                && !level.containsAnyLiquid(there.expandTowards(0, -1.5, 0));
    }

    /** The usual strafing of mobs is a slow walk. */
    static final class Moves extends MoveControl {
        private boolean sidestep;

        Moves(SpecillagerEntity mob) {
            super(mob);
        }

        void sidestep(Vec3 direction) {
            double yaw = Math.toRadians(mob.getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw);
            strafe((float) (direction.z * cos - direction.x * sin), (float) (direction.x * cos + direction.z * sin));
            speedModifier = SPEED;
            sidestep = true;
        }

        /** Vanilla's strafing turns into walking forwards beside water or fire; the way has been checked already. */
        @Override
        public void tick() {
            if (sidestep && operation == Operation.STRAFE) {
                mob.setSpeed((float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
                mob.setZza(strafeForwards);
                mob.setXxa(strafeRight);
                operation = Operation.WAIT;
                sidestep = false;
                return;
            }
            sidestep = false;
            if (operation != Operation.STRAFE) mob.setXxa(0);      // or the last step to the side would go on for a while
            super.tick();
        }
    }
}
