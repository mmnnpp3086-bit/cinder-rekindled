package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Keeps a guard within {@link #RADIUS} blocks of its candle holder while it has no target, and walks it back after a chase. */
class GuardPostGoal extends Goal {
    static final int RADIUS = 2;
    /** Back at the post by teleport if the way back takes longer than this (fell into a hole, bridge gone, ...). */
    private static final int GIVE_UP_TICKS = 600;

    private final ArmoredVillagerEntity guard;
    private int nextTry;
    private int awaySince = -1;

    GuardPostGoal(ArmoredVillagerEntity guard) {
        this.guard = guard;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean away() {
        BlockPos post = guard.holder();
        double dx = guard.getX() - (post.getX() + 0.5), dz = guard.getZ() - (post.getZ() + 0.5);
        double max = RADIUS + 0.5;
        return dx * dx + dz * dz > max * max || Math.abs(guard.getY() - post.getY()) > 3;
    }

    @Override
    public boolean canUse() {
        if (guard.holder() == null || guard.getTarget() != null) {
            awaySince = -1;
            return false;
        }
        if (!away()) {
            awaySince = -1;
            return guard.getRandom().nextInt(reducedTickDelay(160)) == 0;
        }
        if (awaySince < 0) awaySince = guard.tickCount;
        return guard.tickCount >= nextTry;
    }

    @Override
    public void start() {
        BlockPos post = guard.holder();
        boolean away = away();
        nextTry = guard.tickCount + 20;
        if (away && awaySince >= 0 && guard.tickCount - awaySince > GIVE_UP_TICKS) {
            awaySince = -1;
            guard.getNavigation().stop();
            guard.teleportTo(post.getX() + 0.5, post.getY() + 0.1, post.getZ() + 0.5);
            return;
        }
        int dx, dz;
        do {
            dx = guard.getRandom().nextInt(RADIUS * 2 + 1) - RADIUS;
            dz = guard.getRandom().nextInt(RADIUS * 2 + 1) - RADIUS;
        } while (dx * dx + dz * dz > RADIUS * RADIUS || dx == 0 && dz == 0);
        guard.getNavigation().moveTo(post.getX() + dx + 0.5, post.getY(), post.getZ() + dz + 0.5, away ? 1.0 : 0.6);
    }

    @Override
    public boolean canContinueToUse() {
        return guard.holder() != null && guard.getTarget() == null && !guard.getNavigation().isDone();
    }

    @Override
    public void stop() {
        guard.getNavigation().stop();
    }
}
