package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lost sight of his target or too far away: goes around it, waypoint by waypoint to the left or to the right, never straight at it. */
final class SpecillagerFlank {
    private static final double NEAR = 16, FAR = 28;
    /** He does not come closer than this on the way. */
    private static final double KEEP_AWAY = 9;
    private static final int LEG_TICKS = 100, TRIES = 10, PATHS = 4;

    private record Spot(Vec3 at, int side, double score) {}

    private final SpecillagerEntity mob;
    private int side, leg, failed;

    SpecillagerFlank(SpecillagerEntity mob) {
        this.mob = mob;
        side = mob.getRandom().nextBoolean() ? 1 : -1;
    }

    /** The next call picks a new waypoint. */
    void reset() {
        leg = 0;
    }

    void tick(LivingEntity target) {
        if (--leg > 0 && !mob.getNavigation().isDone()) return;
        if (failed > 0 && leg > 0) return;                     // nowhere to go just now, tries again a little later
        leg = LEG_TICKS;
        int paths = 0;
        for (Spot spot : spots(target)) {
            if (++paths > PATHS) break;
            Path path = mob.getNavigation().createPath(BlockPos.containing(spot.at), 1);
            if (path == null || !path.canReach() || passesClose(path, target)) continue;
            side = spot.side;
            failed = 0;
            mob.getNavigation().moveTo(path, 1);
            return;
        }
        side = -side;
        leg = 15;
        if (++failed < 4) return;
        failed = 0;                                            // only one way in: takes it, but keeps his distance
        leg = 40;
        if (mob.distanceTo(target) > NEAR) mob.getNavigation().moveTo(target, 1);
    }

    /** Places around the target, a third to a quarter of the way round; those with a view of it first, then those on the side he is already going. */
    private List<Spot> spots(LivingEntity target) {
        List<Spot> spots = new ArrayList<>();
        Vec3 from = mob.position().subtract(target.position());
        double bearing = Math.atan2(from.z, from.x), distance = Math.clamp(from.horizontalDistance(), NEAR, FAR);
        for (int i = 0; i < TRIES; i++) {
            int way = i % 3 == 2 ? -side : side;
            double angle = bearing + way * Math.toRadians(35 + mob.getRandom().nextDouble() * 65);
            double radius = Math.clamp(distance + mob.getRandom().nextDouble() * 10 - 5, NEAR, FAR);
            Vec3 at = ground(target.getX() + Math.cos(angle) * radius, target.getZ() + Math.sin(angle) * radius, target.getY());
            if (at == null) continue;
            spots.add(new Spot(at, way, (sees(at, target) ? 0 : 10) + (way == side ? 0 : 4) + mob.getRandom().nextDouble() * 3));
        }
        spots.sort(Comparator.comparingDouble(Spot::score));
        return spots;
    }

    private boolean passesClose(Path path, LivingEntity target) {
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            if (path.getNodePos(i).distToCenterSqr(target.position()) < KEEP_AWAY * KEEP_AWAY) return true;
        }
        return false;
    }

    private Vec3 ground(double x, double z, double y) {
        Level level = mob.level();
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 8, z).mutable();
        if (!level.isLoaded(pos)) return null;
        for (int i = 0; i < 20; i++, pos.move(0, -1, 0)) {
            if (!level.getFluidState(pos).isEmpty()) return null;
            if (level.getBlockState(pos).blocksMotion()) return i == 0 ? null : new Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        }
        return null;
    }

    private boolean sees(Vec3 feet, LivingEntity target) {
        return mob.level().clip(new ClipContext(feet.add(0, mob.getEyeHeight(), 0), target.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mob))
                .getType() == HitResult.Type.MISS;
    }
}
