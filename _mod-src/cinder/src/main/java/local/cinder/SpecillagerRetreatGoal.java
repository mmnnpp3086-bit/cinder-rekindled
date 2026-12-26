package local.cinder;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Badly hurt: runs from whoever follows him, patches himself up as soon as nobody does, then goes after his enemy again. */
final class SpecillagerRetreatGoal extends Goal {
    private static final double CLOSE = 16, IN_SIGHT = 32, SPEED = 0.85;      // with the sprinting a little faster than a sprinting player
    /** Not hit for this long, calm for this long, then healing. */
    private static final int HIT_TICKS = 60, CALM_TICKS = 40, HEAL_TICKS = 80;
    /** Cornered or outrun: after this long he turns around and fights for a while. */
    private static final int GIVE_UP_TICKS = 400, FIGHT_TICKS = 200;

    private final SpecillagerEntity mob;
    private LivingEntity enemy;
    private int fled, calm, healing, repath, ready;
    private boolean done;

    SpecillagerRetreatGoal(SpecillagerEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.tickCount >= ready && mob.wantsRetreat();
    }

    @Override
    public boolean canContinueToUse() {
        return !done && mob.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        enemy = mob.getTarget() != null ? mob.getTarget() : mob.getLastHurtByMob();
        fled = calm = healing = repath = 0;
        done = false;
        mob.getNavigation().stop();
        mob.setAggressive(false);
        mob.setSprinting(true);
    }

    @Override
    public void stop() {
        mob.setAction(SpecillagerEntity.ACTION_NONE, ItemStack.EMPTY);
        mob.setSprinting(false);
        mob.getNavigation().stop();
        if (enemy != null && enemy.isAlive() && enemy.level() == mob.level() && enemy.distanceToSqr(mob) < 64 * 64 && mob.canAttack(enemy)) mob.setTarget(enemy);
        enemy = null;
    }

    @Override
    public void tick() {
        if (done) return;                                      // goals are only ended every second tick
        LivingEntity chaser = chaser();
        if (chaser != null) {
            if (healing > 0) mob.setAction(SpecillagerEntity.ACTION_NONE, ItemStack.EMPTY);
            calm = healing = 0;
            mob.setSprinting(true);
            if (++fled > GIVE_UP_TICKS) {
                ready = mob.tickCount + FIGHT_TICKS;
                done = true;
            } else run(chaser);
        } else {
            if (++calm > CALM_TICKS) heal();
            if (healing > 0) mob.sidestep.tick(enemy, 10, 64);          // a sniper far away
        }
    }

    /** Whoever is still after him, null once he got away. */
    private LivingEntity chaser() {
        LivingEntity attacker = mob.getLastHurtByMob();
        if (attacker != null && attacker.isAlive() && mob.tickCount - mob.getLastHurtByMobTimestamp() < HIT_TICKS) return enemy = attacker;
        if (follows(enemy)) return enemy;
        Player near = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), IN_SIGHT, p -> p instanceof Player player && mob.canAttack(player));
        return follows(near) ? near : null;
    }

    private boolean follows(LivingEntity other) {
        if (other == null || !other.isAlive() || other.level() != mob.level() || !mob.canAttack(other)) return false;
        double distance = other.distanceToSqr(mob);
        return distance < CLOSE * CLOSE || distance < IN_SIGHT * IN_SIGHT && mob.getSensing().hasLineOfSight(other);
    }

    private void run(LivingEntity chaser) {
        if (--repath > 0 && !mob.getNavigation().isDone()) return;
        repath = 20;
        for (int i = 0; i < 6; i++) {
            Vec3 to = DefaultRandomPos.getPosAway(mob, 18, 7, chaser.position());
            if (to == null || chaser.distanceToSqr(to) < chaser.distanceToSqr(mob)) continue;
            if (mob.getNavigation().moveTo(to.x, to.y, to.z, SPEED)) return;
        }
    }

    private void heal() {
        if (healing++ == 0) {
            mob.getNavigation().stop();
            mob.setSprinting(false);
            Item kit = CinderRegistry.MEDKIT != null ? CinderRegistry.MEDKIT.get() : Items.GOLDEN_APPLE;
            mob.setAction(SpecillagerEntity.ACTION_HEAL, new ItemStack(kit));
        }
        if (healing % 14 == 1) mob.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 1.1f + mob.getRandom().nextFloat() * 0.2f);
        if (healing >= HEAL_TICKS) {
            mob.patchUp();
            done = true;
        }
    }
}
