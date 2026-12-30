package local.cinder;

import io.redspace.irons_artifice.api.ComposeShotEvent;
import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.data.RecoilState;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.entity.ai.AiGunRange;
import io.redspace.irons_artifice.entity.ai.GunCombatMoveControl;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.menu.GunContainer;
import io.redspace.irons_artifice.registry.IronsArtificeSounds;
import io.redspace.irons_artifice.utils.Utils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

import java.util.EnumSet;

/**
 * How the Musketeer fights. A loaded musket is always fired first, at any distance. With an empty one he reloads while he keeps
 * away, unless the target is within {@link #CLOSE}: then he whistles, charges with the bayonet and goes on with the sword until
 * the target is further away again. Only touched when Iron's Artifice is loaded.
 */
final class MusketeerGoal extends Goal {
    private static final double CLOSE = 10, RANGE = 36;
    /** Runs below 13, backs off below 17, comes closer above 27. */
    private static final AiGunRange BANDS = new AiGunRange((float) RANGE, 13, 17, 27, 0);
    /** Blocks per tick of the musket in the hands of a mob, gravity and lost speed per tick of the bullets. */
    private static final double BULLET_SPEED = 13.5, GRAVITY = 0.05, DRAG = 0.02;
    private static final double ERROR = 0.012;
    private static final double CHARGE_SPEED = 1.35, SWORD_SPEED = 1.1;
    /** Blocks between him and the box of the target: where the thrust begins, and what the bayonet still reaches. */
    private static final double THRUST_AT = 2.2, THRUST_REACH = 3;
    private static final int WHISTLE_TICKS = 14, CHARGE_TICKS = 120, SWORD_COOLDOWN = 20;

    private enum Phase { MUSKET, WHISTLE, CHARGE, THRUST, SWORD }

    private final MusketeerEntity mob;
    private final GunCombatMoveControl mover = new GunCombatMoveControl();
    private Phase phase = Phase.MUSKET;
    /** Ticks in this phase, ticks he sees the target, ticks since he last did, ticks the target has been away. */
    private int ticks, seen, unseen, away;
    private int aiming, aimFor, sinceShot, swing, unreached;
    private boolean reachable;
    /** Times he thought about charging since the target came close. */
    private int near;
    private Vec3 lastPosition = Vec3.ZERO, movement = Vec3.ZERO;
    private LivingEntity last;

    MusketeerGoal(MusketeerEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // ---------------------------------------------------------------- weapons

    static ItemStack gun() {
        ItemStack gun = item("musket");
        GunContainer slots = new GunContainer(gun);
        slots.setItem(0, item("bayonet_attachment_modifier"));
        slots.setChanged();
        return gun;
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("irons_artifice", id)));
    }

    static boolean isReloading(MusketeerEntity mob) {
        return GunItem.isReloading(mob.getMainHandItem());
    }

    static float reloadProgress(MusketeerEntity mob, float partialTick) {
        ReloadState state = ReloadState.get(mob.getMainHandItem());
        return state == null ? 1 : state.percent(partialTick);
    }

    /** Puts the sword away and loads while nobody is around. */
    static void topUp(MusketeerEntity mob) {
        sheathe(mob);
        ItemStack stack = mob.getMainHandItem();
        if (stack.getItem() instanceof GunItem && GunItem.getMagazine(stack).isEmpty() && !GunItem.isReloading(stack)) GunplayManager.attemptStartReload(mob, stack);
    }

    /** The musket goes into the left hand, the sword from his hip into the right. */
    private static void draw(MusketeerEntity mob) {
        ItemStack gun = mob.getMainHandItem();
        if (!(gun.getItem() instanceof GunItem)) return;
        mob.setItemSlot(EquipmentSlot.OFFHAND, gun);
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    private static void sheathe(MusketeerEntity mob) {
        ItemStack gun = mob.getOffhandItem();
        if (!(gun.getItem() instanceof GunItem)) return;
        mob.setItemSlot(EquipmentSlot.MAINHAND, gun);
        mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (ComposeShotEvent event) -> {
            if (event.getEntity() instanceof MusketeerEntity)      // Iron's Artifice makes mobs spread their shots several times as much
                event.getShotProfile().modifyValue(ShotComponents.SPREAD, new ValueModifier(-0.6, ValueModifier.Operation.MULTIPLY_TOTAL));
        });
        NeoForge.EVENT_BUS.addListener((GunShootEvent.Post event) -> {
            if (event.getEntity() instanceof MusketeerEntity mob && !mob.level().isClientSide) mob.shotFired();
        });
    }

    // ---------------------------------------------------------------- goal

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.canAttack(target)
                && (mob.getMainHandItem().getItem() instanceof GunItem || mob.getOffhandItem().getItem() instanceof GunItem);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        sheathe(mob);
        mob.setAggressive(true);
        seen = unseen = 0;
        sinceShot = 100;
        last = null;
        enter(Phase.MUSKET);
    }

    @Override
    public void stop() {
        sheathe(mob);
        mob.setStance(MusketeerEntity.STANCE_NONE);
        mob.setAggressive(false);
        mover.reset();
        mob.getNavigation().stop();
        mob.getMoveControl().strafe(0, 0);
        phase = Phase.MUSKET;
    }

    private void enter(Phase next) {
        phase = next;
        ticks = away = unreached = aiming = near = 0;
        aimFor = 22 + mob.getRandom().nextInt(16);
        mover.reset();
        mob.setStance(switch (next) {
            case MUSKET -> MusketeerEntity.STANCE_NONE;
            case WHISTLE -> MusketeerEntity.STANCE_WHISTLE;
            case CHARGE -> MusketeerEntity.STANCE_CHARGE;
            case THRUST -> MusketeerEntity.STANCE_THRUST;
            case SWORD -> MusketeerEntity.STANCE_SWORD;
        });
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        track(target);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        seen = sees ? seen + 1 : 0;
        unseen = sees ? 0 : unseen + 1;
        ticks++;
        sinceShot++;
        double distance = mob.distanceTo(target);
        away = distance > CLOSE ? away + 1 : 0;
        if (away > 0) near = 0;
        if (phase != Phase.THRUST) mob.getLookControl().setLookAt(target, 40, 40);
        switch (phase) {
            case MUSKET -> musket(target, distance);
            case WHISTLE -> {
                stand();
                if (ticks == 4) mob.whistle();
                if (ticks >= WHISTLE_TICKS) enter(Phase.CHARGE);
            }
            case CHARGE -> charge(target);
            case THRUST -> thrust(target);
            case SWORD -> sword(target);
        }
    }

    private void stand() {
        mob.getNavigation().stop();
        mob.getMoveControl().strafe(0, 0);
        mob.setYRot(mob.yHeadRot);
    }

    // ---------------------------------------------------------------- musket

    private void musket(LivingEntity target, double distance) {
        ItemStack gun = mob.getMainHandItem();
        if (GunItem.getMagazine(gun).isEmpty()) {
            aiming = 0;
            if (sinceShot < 8) {                                 // still behind the smoke
                stand();
                return;
            }
            mob.setStance(MusketeerEntity.STANCE_NONE);
            if (distance <= CLOSE && unseen < 10 && canReach(target)) {
                ReloadState.remove(gun);
                GunplayManager.cancelGunAnimation(mob, gun);
                enter(Phase.WHISTLE);
                return;
            }
            if (!GunItem.isReloading(gun)) GunplayManager.attemptStartReload(mob, gun);
        } else if (!GunItem.isReloading(gun) && distance <= RANGE && (aiming > 0 ? unseen < 5 : seen >= 5)) {
            mob.setStance(MusketeerEntity.STANCE_AIM);
            stand();
            if (++aiming >= (distance <= CLOSE ? 12 : aimFor) && seen > 0 && fire(aim(target))) {
                sinceShot = 0;
                aimFor = 22 + mob.getRandom().nextInt(16);
                mob.setNoActionTime(0);
            }
            return;
        } else {
            aiming = 0;
            mob.setStance(MusketeerEntity.STANCE_NONE);
        }
        mover.tick(mob, target, BANDS, mover.selectKiting(distance * distance, unseen < 10, BANDS), 1);
    }

    /** Asked twice a second; whoever stands on a tower gets no charge but the next bullet. */
    private boolean canReach(LivingEntity target) {
        if (near++ % 10 == 0) {
            Path path = mob.getNavigation().createPath(target, 1);
            reachable = path != null && path.canReach();
        }
        return reachable;
    }

    // ---------------------------------------------------------------- bayonet

    private void charge(LivingEntity target) {
        if (away >= 10) enter(Phase.MUSKET);
        else if (gap(target) <= THRUST_AT && unseen == 0) {
            enter(Phase.THRUST);
            mob.playSound(IronsArtificeSounds.BAYONET_USE.get(), 1, 1);
        } else if (ticks > CHARGE_TICKS) sword();
        else if (ticks % 4 == 1) mob.getNavigation().moveTo(target, CHARGE_SPEED);
    }

    private void thrust(LivingEntity target) {
        if (ticks <= 3) {                                      // the last step
            mob.getLookControl().setLookAt(target, 60, 60);
            if (gap(target) > 1) mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), CHARGE_SPEED);
        }
        if (ticks == 3) {
            mob.getNavigation().stop();
            if (gap(target) <= THRUST_REACH && unseen < 3 && mob.stab(target)) mob.playSound(IronsArtificeSounds.BAYONET_HIT.get(), 1, 1);
        }
        if (ticks >= 11) sword();
    }

    /** Between his middle and the box of the target. */
    private double gap(LivingEntity target) {
        return Math.sqrt(target.getBoundingBox().distanceToSqr(mob.position().add(0, mob.getBbHeight() * 0.6, 0)));
    }

    // ---------------------------------------------------------------- sword

    private void sword() {
        draw(mob);
        mob.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8f, 1.2f);
        enter(Phase.SWORD);
        swing = 9;
    }

    private void sword(LivingEntity target) {
        boolean close = mob.isWithinMeleeAttackRange(target);
        unreached = close || !mob.getNavigation().isDone() ? 0 : unreached + 1;
        if (away >= 10 || unreached > 60) {
            sheathe(mob);
            mob.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.6f, 0.9f);
            enter(Phase.MUSKET);
            return;
        }
        if (close && unseen == 0 && gap(target) < 1.1) mob.getNavigation().stop();
        else if (ticks % 5 == 1) {
            Path path = mob.getNavigation().createPath(target, 1);
            if (path != null && path.canReach()) mob.getNavigation().moveTo(path, SWORD_SPEED);
            else if (!close) mob.getNavigation().stop();
        }
        if (--swing <= 0 && close && unseen == 0) {
            swing = SWORD_COOLDOWN;
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(target);
        }
    }

    // ---------------------------------------------------------------- aim

    /** The recoil of the shot before does not throw him off. */
    private boolean fire(Vec3 direction) {
        RecoilState recoil = RecoilState.current(mob, mob.level().getGameTime());
        Vec2 rotation = Utils.rotationFromDirection(direction);
        return GunplayManager.tryFire(mob, Vec3.directionFromRotation(rotation.x + recoil.pitch(), rotation.y - recoil.yaw())).fired();
    }

    /** Players do not report a speed to the server, so it is measured. */
    private void track(LivingEntity target) {
        Vec3 position = target.position(), step = position.subtract(lastPosition);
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
