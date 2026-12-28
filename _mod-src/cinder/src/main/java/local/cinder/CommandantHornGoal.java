package local.cinder;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.List;

/** Blows the horn as soon as a pillager mob around him is hurt, at most every 45 seconds. He stands still for it. */
final class CommandantHornGoal extends Goal {
    /** Length of the animation, and when the horn is at his mouth (tools/anim.py: LEN, BLOW). */
    private static final int TICKS = 128, BLOW = 40;
    private static final int CHECK_EVERY = 10;

    private final CommandantEntity mob;
    private int ticks, nextCheck;

    CommandantHornGoal(CommandantEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!mob.hornReady() || mob.tickCount < nextCheck) return false;
        nextCheck = mob.tickCount + CHECK_EVERY;
        return !mob.hurtPillagers().isEmpty();
    }

    @Override
    public void start() {
        ticks = 0;
        mob.getNavigation().stop();
        mob.setAction(CommandantEntity.ACTION_HORN);
    }

    @Override
    public void tick() {
        if (++ticks != BLOW) return;
        List<LivingEntity> hurt = mob.hurtPillagers();
        if (hurt.isEmpty()) ticks = TICKS;                     // too late for whoever it was
        else mob.blowHorn(hurt);
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < TICKS;
    }

    @Override
    public void stop() {
        mob.setAction(CommandantEntity.ACTION_NONE);
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
