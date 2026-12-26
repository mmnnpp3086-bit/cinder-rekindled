package local.cinder;

import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import local.cinderarms.ChargeShot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * How the Tallboy fights. Further than 16 blocks away he stands still, charges the Gerät 06 for 3 s and fires one fast shot, then walks on.
 * Within 16 blocks he stops charging and fires bursts of two or three. Only touched when Iron's Artifice and cinder_arms are loaded.
 */
final class TallboyGunGoal extends Goal {
    private static final double CLOSE = 16, RANGE = 64, STOP_AT = 11;
    private static final int CHARGE_TICKS = ChargeShot.CHARGE_MS / 50 + 2;
    /** Clients are told that he is charging this often, see ChargeShot. */
    private static final int ANNOUNCE_TICKS = 10;
    private static final int BURST_GAP = 5;
    /** Blocks per tick of the Gerät 06 without charge from the hands of a mob (Bullet.BASE_SPEED * 0.75 * 0.75, see IGunslingerMob.applyDefaultMobNerfs), gravity of the bullets and the share of their speed they lose per tick. */
    private static final double BULLET_SPEED = 6.75, GRAVITY = 0.05, DRAG = 0.02;

    private enum Phase { READY, CHARGING, BURST }

    private final TallboyEntity mob;
    private Phase phase = Phase.READY;
    private int ticks, shots, cooldown, seen, unseen, repath;
    private Vec3 lastPosition = Vec3.ZERO, movement = Vec3.ZERO;
    private LivingEntity last;

    TallboyGunGoal(TallboyEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static ItemStack gun() {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cinder_arms", "geraet_06")));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.canAttack(target) && mob.getMainHandItem().getItem() instanceof GunItem;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        cooldown = 10;
        seen = unseen = repath = 0;
        last = null;
    }

    @Override
    public void stop() {
        stopCharging();
        phase = Phase.READY;
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    private void stopCharging() {
        if (phase == Phase.CHARGING) ChargeShot.mobAbort(mob);
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        track(target);
        mob.getLookControl().setLookAt(target, 15f, 60f);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        seen = sees ? seen + 1 : 0;
        unseen = sees ? 0 : unseen + 1;
        double distance = Math.sqrt(mob.distanceToSqr(target.getX(), mob.getY(), target.getZ()));
        if (mob.isStomping()) {
            stopCharging();
            phase = Phase.READY;
            cooldown = Math.max(cooldown, 8);
            return;
        }
        ItemStack gun = mob.getMainHandItem();
        RandomSource random = mob.getRandom();
        switch (phase) {
            case READY -> {
                if (cooldown > 0) cooldown--;
                if (GunItem.isReloading(gun)) break;
                if (GunItem.getMagazine(gun).isEmpty()) GunplayManager.attemptStartReload(mob, gun);
                else if (cooldown == 0 && seen >= 8 && distance <= RANGE) {
                    ticks = 0;
                    if (distance <= CLOSE) burst(6, random);
                    else phase = Phase.CHARGING;
                }
            }
            case CHARGING -> {
                ticks++;
                if (distance <= CLOSE) {
                    stopCharging();
                    burst(4, random);
                } else if (unseen > 25) {
                    stopCharging();
                    phase = Phase.READY;
                    cooldown = 10;
                } else if (ticks >= CHARGE_TICKS && sees) {
                    phase = Phase.READY;
                    cooldown = 30 + random.nextInt(25);
                    if (ChargeShot.mobRelease(mob, aim(target, BULLET_SPEED * (1 + ChargeShot.BONUS), 0.004), ChargeShot.CHARGE_MS)) {
                        mob.level().broadcastEntityEvent(mob, TallboyEntity.EVENT_CHARGED_SHOT);
                    }
                } else if (ticks % ANNOUNCE_TICKS == 4) {
                    ChargeShot.mobCharging(mob, ticks * 50);
                }
            }
            case BURST -> {
                if (--ticks > 0 || FireDelayState.isActive(mob, gun)) break;
                if (shots > 0 && unseen < 10 && GunplayManager.tryFire(mob, aim(target, BULLET_SPEED, 0.018)).fired()) {
                    mob.level().broadcastEntityEvent(mob, TallboyEntity.EVENT_SHOT);
                    shots--;
                    ticks = BURST_GAP;
                } else {
                    shots = 0;
                }
                if (shots == 0) {
                    phase = Phase.READY;
                    cooldown = 24 + random.nextInt(18);
                }
            }
        }
        move(target, distance, sees);
    }

    private void burst(int delay, RandomSource random) {
        phase = Phase.BURST;
        shots = 2 + random.nextInt(2);
        ticks = delay;
    }

    /** Stands still to shoot, otherwise stalks closer. */
    private void move(LivingEntity target, double distance, boolean sees) {
        if (phase != Phase.READY || sees && distance < STOP_AT) {
            mob.getNavigation().stop();
            repath = 0;
        } else if (--repath <= 0) {
            repath = 15;
            mob.getNavigation().moveTo(target, 1);
        }
    }

    /** Players do not report a speed to the server, so it is measured. */
    private void track(LivingEntity target) {
        Vec3 position = target.position();
        Vec3 step = position.subtract(lastPosition);
        movement = target != last || step.lengthSqr() > 9 ? Vec3.ZERO : movement.lerp(step, 0.25);
        last = target;
        lastPosition = position;
    }

    /** Leads the target and holds over for the drop; error in radians. */
    private Vec3 aim(LivingEntity target, double speed, double error) {
        Vec3 eye = mob.getEyePosition(), at = target.position().add(0, target.getBbHeight() * 0.6, 0);
        double time = -Math.log(1 - Math.min(0.9, eye.distanceTo(at) * DRAG / speed)) / DRAG;
        at = at.add(movement.x * time, 0, movement.z * time).add(0, GRAVITY * time * Math.max(0, time - 1) / 2, 0);
        RandomSource random = mob.getRandom();
        return at.subtract(eye).normalize().add(random.nextGaussian() * error, random.nextGaussian() * error, random.nextGaussian() * error).normalize();
    }
}
