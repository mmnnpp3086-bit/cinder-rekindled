package local.shiprecorder;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.data.RecoilState;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.utils.Utils;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Shoots with an Iron's Artifice gun from a ship or a rope, without taking a step. While it runs, no other goal of the
 * mob gets to move or turn it. Only load this class if Iron's Artifice is there.
 */
final class PassengerGunGoal extends Goal {
    private static final TagKey<EntityType<?>> TARGETS = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("ship_recorder", "passenger_targets"));
    /** The ship hovers more than 40 blocks up, so this has to be more than what the mob does on the ground. */
    private static final double RANGE = 96.0;
    /** Sills, railings and the deck edge this close to the eye do not stop a shot. */
    private static final double OWN_HULL = 4.0;
    /** Falli: blocks per tick, and what the bullet loses. */
    private static final double BULLET_SPEED = 6.075, GRAVITY = 0.05, DRAG = 0.02;
    private static final double ERROR = 0.024;
    private static final int SEARCH_EVERY = 8, LOOK_EVERY = 3, AIM_TICKS = 8;

    private final Mob mob;
    @Nullable
    private final SubLevel ship;
    /** After an error the mob only stands there, instead of stopping the server. */
    private boolean broken;
    private boolean sees;
    private int aimed;
    private int unseen;
    private int cooldown;
    private int string;
    private Vec3 lastPosition = Vec3.ZERO;
    private Vec3 movement = Vec3.ZERO;

    private PassengerGunGoal(Mob mob, @Nullable SubLevel ship) {
        this.mob = mob;
        this.ship = ship;
        this.string = nextString();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(PassengerGunGoal::onShoot);
    }

    /** @return false if the mob has no gun */
    static boolean giveTo(Mob mob, @Nullable SubLevel ship) {
        if (!(mob.getMainHandItem().getItem() instanceof GunItem)) {
            return false;
        }
        mob.goalSelector.addGoal(-1, new PassengerGunGoal(mob, ship));
        mob.targetSelector.disableControlFlag(Flag.TARGET);
        return true;
    }

    static void takeFrom(Mob mob) {
        PassengerGunGoal goal = of(mob);
        if (goal == null) {
            return;
        }
        // not removeAllGoals: that does not stop it, and as it cannot be interrupted, the mob could never walk or fight again
        mob.goalSelector.removeGoal(goal);
        mob.targetSelector.enableControlFlag(Flag.TARGET);
        mob.setTarget(null);
    }

    @Nullable
    private static PassengerGunGoal of(Mob mob) {
        for (WrappedGoal goal : mob.goalSelector.getAvailableGoals()) {
            if (goal.getGoal() instanceof PassengerGunGoal found) {
                return found;
            }
        }
        return null;
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
    }

    @Override
    public void tick() {
        if (broken) {
            return;
        }
        try {
            act();
        } catch (RuntimeException e) {
            broken = true;
            mob.setTarget(null);
            ShipRecorder.LOGGER.error("{} stops shooting from the ship", mob, e);
        }
    }

    private void act() {
        cooldown--;
        LivingEntity target = mob.getTarget();
        if (target != null && (!canShootAt(target) || unseen > 40)) {
            mob.setTarget(null);
            target = null;
        }
        if (target == null) {
            mob.setAggressive(false);
            if ((mob.tickCount + mob.getId()) % SEARCH_EVERY == 0) {
                search();
            }
            return;
        }
        Vec3 step = target.position().subtract(lastPosition);
        movement = step.lengthSqr() > 9.0 ? Vec3.ZERO : movement.lerp(step, 0.25);
        lastPosition = target.position();
        if ((mob.tickCount + mob.getId()) % LOOK_EVERY == 0) {
            sees = sees(target);
        }
        aimed = sees ? aimed + 1 : 0;
        unseen = sees ? 0 : unseen + 1;
        mob.setAggressive(true);
        mob.getLookControl().setLookAt(target, 40.0F, 90.0F);
        ItemStack gun = mob.getMainHandItem();
        if (GunItem.isReloading(gun)) {
            return;
        }
        if (GunItem.getMagazine(gun).isEmpty()) {
            GunplayManager.attemptStartReload(mob, gun);
        } else if (cooldown <= 0 && aimed >= AIM_TICKS && fire(aim(target))) {
            RandomSource random = mob.getRandom();
            cooldown = 7 + random.nextInt(5);
            if (--string <= 0) {
                string = nextString();
                cooldown += 12 + random.nextInt(14);
            }
        }
    }

    private int nextString() {
        return 4 + mob.getRandom().nextInt(4);
    }

    private boolean canShootAt(LivingEntity target) {
        return target.isAlive() && target.level() == mob.level() && target.getType().is(TARGETS) && mob.canAttack(target) && mob.distanceToSqr(target) < RANGE * RANGE;
    }

    /** Players first, then whoever is nearest. */
    private void search() {
        mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(RANGE), this::canShootAt).stream()
            .sorted(Comparator.<LivingEntity>comparingInt(entity -> entity instanceof Player ? 0 : 1).thenComparingDouble(mob::distanceToSqr))
            .limit(6).filter(this::sees).findFirst().ifPresent(target -> {
                mob.setTarget(target);
                lastPosition = target.position();
                movement = Vec3.ZERO;
                sees = true;
                aimed = unseen = 0;
            });
    }

    private boolean sees(LivingEntity target) {
        Vec3 eye = mob.getEyePosition();
        Vec3 at = chest(target);
        Vec3 way = at.subtract(eye);
        if (way.length() <= OWN_HULL) {
            return free(eye, at, ship);
        }
        Vec3 outside = eye.add(way.normalize().scale(OWN_HULL));
        return free(eye, outside, ship) && free(outside, at, null);
    }

    private boolean free(Vec3 from, Vec3 to, @Nullable SubLevel ignored) {
        return clip(mob.level(), mob, from, to, ignored).getType() == HitResult.Type.MISS;
    }

    private static HitResult clip(Level level, Entity entity, Vec3 from, Vec3 to, @Nullable SubLevel ignored) {
        ClipContext ray = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
        if (ignored != null) {
            ((ClipContextExtension) ray).sable$setIgnoredSubLevel(ignored);
        }
        return level.clip(ray);
    }

    private static Vec3 chest(LivingEntity target) {
        return target.position().add(0.0, target.getBbHeight() * 0.65, 0.0);
    }

    private Vec3 aim(LivingEntity target) {
        Vec3 eye = mob.getEyePosition();
        Vec3 at = chest(target);
        double time = -Math.log(1.0 - Math.min(0.9, eye.distanceTo(at) * DRAG / BULLET_SPEED)) / DRAG;
        at = at.add(movement.x * time, GRAVITY * time * Math.max(0.0, time - 1.0) / 2.0, movement.z * time);
        RandomSource random = mob.getRandom();
        return at.subtract(eye).normalize().add(random.nextGaussian() * ERROR, random.nextGaussian() * ERROR, random.nextGaussian() * ERROR).normalize();
    }

    /** The way that the ship moves the mob must not count as walking, which would spread the shots. */
    private boolean fire(Vec3 direction) {
        RecoilState recoil = RecoilState.current(mob, mob.level().getGameTime());
        Vec2 rotation = Utils.rotationFromDirection(direction);
        Vec3 steady = Vec3.directionFromRotation(rotation.x + recoil.pitch(), rotation.y - recoil.yaw());
        double x = mob.xOld;
        double y = mob.yOld;
        double z = mob.zOld;
        mob.xOld = mob.getX();
        mob.yOld = mob.getY();
        mob.zOld = mob.getZ();
        try {
            return GunplayManager.tryFire(mob, steady).fired();
        } finally {
            mob.xOld = x;
            mob.yOld = y;
            mob.zOld = z;
        }
    }

    /** Lets the bullet start outside, if a part of the own ship is right in front of the gun. */
    private static void onShoot(GunShootEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        PassengerGunGoal goal = of(mob);
        if (goal == null || goal.ship == null) {
            return;
        }
        Vec3 outside = event.getOrigin().add(event.getDirection().normalize().scale(OWN_HULL));
        if (!goal.free(event.getOrigin(), outside, null)) {
            event.setOrigin(outside);
        }
    }
}
