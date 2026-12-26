package local.cinder;

import io.redspace.irons_artifice.api.ComposeShotEvent;
import io.redspace.irons_artifice.data.RecoilState;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.entity.ai.AiGunRange;
import io.redspace.irons_artifice.entity.ai.GunCombatMoveControl;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.menu.GunContainer;
import io.redspace.irons_artifice.utils.Utils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

import java.util.EnumSet;

/**
 * How the Specillager fights: always moving, quick aimed single shots in strings of four to seven, a new magazine after 20.
 * He keeps his distance, goes around his target when he cannot see it, and does not shoot while he steps out of somebody's view.
 * Only touched when Iron's Artifice and cinder_arms are loaded.
 */
final class SpecillagerGunGoal extends Goal {
    private static final double RANGE = 48;
    /** Distances he likes to keep: backs off below 16, comes closer above 32. */
    private static final AiGunRange BANDS = new AiGunRange((float) RANGE, 8, 16, 32, 0);
    /** Blocks per tick of the Falli in the hands of a mob (Bullet.BASE_SPEED * 0.9 * 0.75, and 0.75 again for the suppressor), gravity and lost speed per tick of the bullets. */
    private static final double BULLET_SPEED = 6.075, GRAVITY = 0.05, DRAG = 0.02;
    private static final double ERROR = 0.032;

    private final SpecillagerEntity mob;
    private final GunCombatMoveControl mover = new GunCombatMoveControl();
    private final SpecillagerFlank flank;
    private int cooldown, string, seen, unseen;
    /** Ticks he still dodges, then ticks he stands up to the look and shoots. */
    private int dodge, open;
    private boolean backing;
    private Vec3 lastPosition = Vec3.ZERO, movement = Vec3.ZERO;
    private LivingEntity last;

    SpecillagerGunGoal(SpecillagerEntity mob) {
        this.mob = mob;
        flank = new SpecillagerFlank(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static ItemStack gun() {
        ItemStack gun = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cinder_arms", "falli")));
        GunContainer slots = new GunContainer(gun);
        slots.setItem(0, attachment("scope_attachment_modifier"));
        slots.setItem(1, attachment("suppressor_attachment_modifier"));
        slots.setChanged();
        return gun;
    }

    private static ItemStack attachment(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("irons_artifice", id)));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, SpecillagerGunGoal::onCompose);
    }

    /** Iron's Artifice makes mobs spread their shots several times as much; he is trained. */
    private static void onCompose(ComposeShotEvent event) {
        if (!(event.getEntity() instanceof SpecillagerEntity)) return;
        event.getShotProfile().modifyValue(ShotComponents.SPREAD,
                new ValueModifier(-0.75, ValueModifier.Operation.MULTIPLY_TOTAL));
    }

    /** Fresh magazine while nobody is around. */
    static void topUp(SpecillagerEntity mob) {
        ItemStack stack = mob.getMainHandItem();
        if (stack.getItem() instanceof GunItem gun && !GunItem.isReloading(stack) && GunItem.getMagazine(stack).count() < gun.magazineCapacity()) {
            GunplayManager.attemptStartReload(mob, stack);
        }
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
        cooldown = 8;
        string = nextString();
        seen = unseen = open = 0;
        dodge = dodgeTicks();
        backing = false;
        flank.reset();
        last = null;
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mover.reset();
        mob.getNavigation().stop();
        mob.getMoveControl().strafe(0, 0);
    }

    private int dodgeTicks() {
        return 25 + mob.getRandom().nextInt(20);
    }

    private int nextString() {
        return 4 + mob.getRandom().nextInt(4);
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        track(target);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        seen = sees ? seen + 1 : 0;
        unseen = sees ? 0 : unseen + 1;
        double distance = mob.distanceTo(target);
        mob.getLookControl().setLookAt(target, 40, 40);
        ItemStack gun = mob.getMainHandItem();
        if (mob.hiding > 0) {                                  // just teleported: loads first
            topUp(mob);
            mob.sidestep.tick(target, 14, 64);
            return;
        }
        boolean dodging = dodge(target);
        cooldown--;
        if (!GunItem.isReloading(gun)) {
            if (GunItem.getMagazine(gun).isEmpty()) GunplayManager.attemptStartReload(mob, gun);
            else if (!dodging) shoot(target, distance);
        }
        if (dodging) {
            mover.reset();
            flank.reset();
        } else move(target, distance, sees || unseen < 10);
    }

    /** Out of the view of whoever looks at him for a while, then a moment to shoot, and so on. */
    private boolean dodge(LivingEntity target) {
        if (open > 0) {
            open--;
            return false;
        }
        if (!mob.sidestep.tick(target, 14, 32)) return false;
        if (--dodge <= 0) {
            dodge = dodgeTicks();
            open = 22 + mob.getRandom().nextInt(16);
        }
        return true;
    }

    private void move(LivingEntity target, double distance, boolean sees) {
        backing = sees && distance < (backing ? 19 : 15);
        if (backing) {
            flank.reset();
            if (!mob.sidestep.back(target)) mover.tick(mob, target, BANDS, GunCombatMoveControl.PositionMode.FLEE, 1);
        } else if (!sees || distance > 32) {
            mover.reset();
            flank.tick(target);
        } else {
            flank.reset();
            mover.tick(mob, target, BANDS, GunCombatMoveControl.PositionMode.ORBIT, 1);
        }
    }

    private void shoot(LivingEntity target, double distance) {
        if (cooldown > 0 || seen < 6 || distance > RANGE) return;
        if (!fire(aim(target))) return;
        RandomSource random = mob.getRandom();
        cooldown = 7 + random.nextInt(5);
        if (--string <= 0) {
            string = nextString();
            cooldown += 12 + random.nextInt(14);
        }
    }

    /** Neither his own steps nor the recoil of the shot before throw him off. */
    private boolean fire(Vec3 direction) {
        RecoilState recoil = RecoilState.current(mob, mob.level().getGameTime());
        Vec2 rotation = Utils.rotationFromDirection(direction);
        Vec3 steady = Vec3.directionFromRotation(rotation.x + recoil.pitch(), rotation.y - recoil.yaw());
        double x = mob.xOld, y = mob.yOld, z = mob.zOld;
        mob.xOld = mob.getX();                                 // the penalty for moving is measured from these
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

    /** Players do not report a speed to the server, so it is measured. */
    private void track(LivingEntity target) {
        Vec3 position = target.position();
        Vec3 step = position.subtract(lastPosition);
        movement = target != last || step.lengthSqr() > 9 ? Vec3.ZERO : movement.lerp(step, 0.25);
        last = target;
        lastPosition = position;
    }

    /** Leads the target and holds over for the drop. */
    private Vec3 aim(LivingEntity target) {
        Vec3 eye = mob.getEyePosition(), at = target.position().add(0, target.getBbHeight() * 0.65, 0);
        double time = -Math.log(1 - Math.min(0.9, eye.distanceTo(at) * DRAG / BULLET_SPEED)) / DRAG;
        at = at.add(movement.x * time, 0, movement.z * time).add(0, GRAVITY * time * Math.max(0, time - 1) / 2, 0);
        RandomSource random = mob.getRandom();
        return at.subtract(eye).normalize().add(random.nextGaussian() * ERROR, random.nextGaussian() * ERROR, random.nextGaussian() * ERROR).normalize();
    }
}
