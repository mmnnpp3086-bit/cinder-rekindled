package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * Pillager on five block high steam powered stilts with a Gerät 06. Charges his shots from far away ({@link TallboyGunGoal}),
 * fires short bursts within 16 blocks and rams a stilt into whatever stands below him.
 * Walking, step sounds and smoke are made by each client on its own (client/TallboyClient, client/TallboyRig).
 */
public class TallboyEntity extends AbstractIllager {
    /** Entity events: normal shot, charged shot, bell rung because he spotted someone. */
    public static final byte EVENT_SHOT = 100, EVENT_CHARGED_SHOT = 101, EVENT_BELL = 102;
    /** Same as TallboyRig.STOMP_TICKS, which is when the blade lands on the clients. */
    private static final int STOMP_TICKS = 16;
    private static final int STOMP_COOLDOWN = 35;
    private static final double STOMP_REACH = 2, STOMP_RADIUS = 1.4;
    private static final float STOMP_DAMAGE = 12;
    private static final int BELL_COOLDOWN = 200;
    /** Height of his soles on the stilts, below that there is only metal. */
    private static final double RIDER_FROM = 5.2;
    /** An explosion this far from him only shakes the stilts. */
    private static final double EXPLOSION_REACH = 4;

    private static final EntityDataAccessor<Integer> STOMPS = SynchedEntityData.defineId(TallboyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> STOMP_AT = SynchedEntityData.defineId(TallboyEntity.class, EntityDataSerializers.VECTOR3);

    private int stompTicks, stompCooldown, lastClang = -1;
    private long nextBell;
    /** client/TallboyClient.State, only set on clients. */
    @Nullable
    public Object clientState;

    public TallboyEntity(EntityType<? extends TallboyEntity> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
        setPathfindingMalus(PathType.WATER, 0f);
        setPathfindingMalus(PathType.WATER_BORDER, 0f);
        xpReward = 25;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80)
                .add(Attributes.ARMOR, 12)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0.21)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1)
                .add(Attributes.STEP_HEIGHT, 2)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.ATTACK_DAMAGE, STOMP_DAMAGE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STOMPS, 0);
        builder.define(STOMP_AT, new Vector3f());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        if (hasGuns()) goalSelector.addGoal(2, new TallboyGunGoal(this));
        goalSelector.addGoal(8, new RandomStrollGoal(this, 0.9));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 32f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, ArmoredVillagerEntity.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    static boolean hasGuns() {
        return ModList.get().isLoaded("irons_artifice") && ModList.get().isLoaded("cinder_arms");
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (hasGuns() && getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, TallboyGunGoal.gun());
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Nobody inside a savezone, asked again all the time by the target goals. */
    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof ServerPlayer player && GameManager.inSaveZone(player.server, player)) return false;
        return super.canAttack(target);
    }

    /** Rings the bell on his stilt when he spots somebody. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        boolean idle = getTarget() == null;
        super.setTarget(target);
        if (!idle || getTarget() == null || level().isClientSide || level().getGameTime() < nextBell) return;
        nextBell = level().getGameTime() + BELL_COOLDOWN;
        level().broadcastEntityEvent(this, EVENT_BELL);
    }

    // ---------------------------------------------------------------- stomp

    boolean isStomping() {
        return stompTicks > 0;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (stompCooldown > 0) stompCooldown--;
        if (stompTicks > 0) {
            getNavigation().stop();
            if (--stompTicks == 0) stompLands((ServerLevel) level());
        } else if (stompCooldown == 0 && onGround() && tickCount % 2 == 0) {
            LivingEntity victim = findBelow();
            if (victim != null) startStomp(victim);
        }
    }

    /** His target, or anybody else he would shoot at, no more than two blocks away. */
    @Nullable
    private LivingEntity findBelow() {
        LivingEntity target = getTarget();
        if (target != null && isBelow(target)) return target;
        for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(STOMP_REACH + 1, 3, STOMP_REACH + 1))) {
            if ((other instanceof Player || other instanceof AbstractVillager || other instanceof IronGolem || other instanceof ArmoredVillagerEntity)
                    && isBelow(other)) return other;
        }
        return null;
    }

    private boolean isBelow(LivingEntity other) {
        double dx = other.getX() - getX(), dz = other.getZ() - getZ(), dy = other.getY() - getY(), reach = STOMP_REACH + other.getBbWidth() / 2;
        return dx * dx + dz * dz <= reach * reach && dy > -2 && dy < 2.5 && other.isAlive() && canAttack(other) && !isAlliedTo(other)
                && !(other instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    /** Aims at where the victim stands now, so whoever keeps moving gets away. */
    private void startStomp(LivingEntity victim) {
        stompTicks = STOMP_TICKS;
        stompCooldown = STOMP_TICKS + STOMP_COOLDOWN;
        entityData.set(STOMP_AT, victim.position().toVector3f());
        entityData.set(STOMPS, entityData.get(STOMPS) + 1);
    }

    private void stompLands(ServerLevel level) {
        Vec3 at = stompPosition();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(STOMP_RADIUS + 1, 1.5, STOMP_RADIUS + 1))) {
            if (victim == this || isAlliedTo(victim) || !canAttack(victim)) continue;
            double dx = victim.getX() - at.x, dz = victim.getZ() - at.z, reach = STOMP_RADIUS + victim.getBbWidth() / 2;
            if (dx * dx + dz * dz > reach * reach) continue;
            if (victim.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
                double fx = victim.getX() - getX(), fz = victim.getZ() - getZ();
                if (fx * fx + fz * fz < 1.0E-4) fx = 0.01;
                victim.knockback(0.9, -fx, -fz);
            }
        }
    }

    public int stompCount() {
        return entityData.get(STOMPS);
    }

    public Vec3 stompPosition() {
        return new Vec3(entityData.get(STOMP_AT));
    }

    // ---------------------------------------------------------------- hits

    /** The part that can be hurt: the pillager himself, from the soles up. */
    private AABB riderBox() {
        AABB box = getBoundingBox();
        return new AABB(box.minX, box.minY + RIDER_FROM, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** Whether a shot flying along this way reaches the pillager; what only touches the stilts bounces off. */
    boolean shotHitsRider(Vec3 position, Vec3 movement) {
        AABB rider = riderBox().inflate(0.25).expandTowards(getDeltaMovement().scale(3));
        Vec3 from = position.subtract(movement);
        return rider.contains(position) || rider.clip(from, position.add(movement.scale(2)).add(movement.normalize().scale(4))).isPresent();
    }

    private boolean meleeHitsRider(LivingEntity attacker) {
        Vec3 eye = attacker.getEyePosition();
        AABB rider = riderBox();
        if (!(attacker instanceof Player player)) return rider.distanceToSqr(eye) <= 9;
        // nobody reaches him from the ground, the extra block below is only for lag and long weapons
        if (eye.y + player.entityInteractionRange() < rider.minY) return false;
        AABB aimed = rider.inflate(0.2);
        return aimed.contains(eye) || aimed.clip(eye, eye.add(player.getViewVector(1).scale(player.entityInteractionRange() + 1))).isPresent();
    }

    private boolean onlyHitsStilts(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Entity direct = source.getDirectEntity();
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            Vec3 center = source.getSourcePosition();
            return center != null && riderBox().distanceToSqr(center) > EXPLOSION_REACH * EXPLOSION_REACH;
        }
        if (direct instanceof Projectile) return !shotHitsRider(direct.position(), direct.getDeltaMovement());
        if (direct instanceof LivingEntity attacker) return !source.is(DamageTypes.THORNS) && !meleeHitsRider(attacker);
        if (direct != null) return riderBox().distanceToSqr(direct.position()) > 9;
        return touchesStilts(source);
    }

    /** Things he only stands in. */
    private static boolean touchesStilts(DamageSource source) {
        return source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.CAMPFIRE) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && isAlive() && onlyHitsStilts(source)) {
            if (!touchesStilts(source)) clang(source.getSourcePosition());
            return false;
        }
        return super.hurt(source, amount);
    }

    /** The only thing that happens when a stilt is hit. Once per tick, a shotgun hits with many pellets. */
    void clang(@Nullable Vec3 at) {
        if (level().isClientSide || lastClang == tickCount) return;
        lastClang = tickCount;
        double y = at == null ? getY() + 1.5 : Math.clamp(at.y, getY(), getY() + RIDER_FROM);
        level().playSound(null, getX(), y, getZ(), CinderRegistry.TALLBOY_CLANG.get(), SoundSource.HOSTILE, 2f, 0.92f + random.nextFloat() * 0.16f);
    }

    /** Client: he staggers, away from where it came from. */
    @Override
    public void handleDamageEvent(DamageSource source) {
        super.handleDamageEvent(source);
        local.cinder.client.TallboyClient.hit(this, source.getSourcePosition());
    }

    /** Cancelled on both sides, so there is no sound of a failed attack either. */
    private static void onMelee(AttackEntityEvent event) {
        if (!(event.getTarget() instanceof TallboyEntity tallboy) || tallboy.meleeHitsRider(event.getEntity())) return;
        event.setCanceled(true);
        tallboy.clang(event.getEntity().getEyePosition());
    }

    // ---------------------------------------------------------------- body

    /** Set while the full tick runs. Entity Culling only calls aiStep() for mobs out of sight. */
    private boolean fullTick;

    @Override
    public void tick() {
        fullTick = true;
        super.tick();
        fullTick = false;
        if (level().isClientSide) local.cinder.client.TallboyClient.tick(this);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && !fullTick) {
            // out of sight he still has to walk, or nobody hears his steps
            yBodyRotO = yBodyRot;
            yBodyRot = Mth.rotLerp(0.5f, yBodyRot, getYRot());
            local.cinder.client.TallboyClient.tick(this);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHOT || id == EVENT_CHARGED_SHOT || id == EVENT_BELL) local.cinder.client.TallboyClient.event(this, id);
        else super.handleEntityEvent(id);
    }

    /** The legs reach further out than the box when he walks. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2, 0.5, 2);
    }

    /** Looks straight down at somebody between his stilts. */
    @Override
    public int getMaxHeadXRot() {
        return 75;
    }

    /** There is room to walk between the stilts. */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public int getMaxFallDistance() {
        return 5;
    }

    @Override
    protected int calculateFallDamage(float distance, float multiplier) {
        return super.calculateFallDamage(distance - 5, multiplier);
    }

    @Override
    public boolean canBeLeader() {
        return false;
    }

    @Override
    public void applyRaidBuffs(ServerLevel level, int wave, boolean unused) {}

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // ---------------------------------------------------------------- sounds

    /** Made by the clients when a stilt really touches the ground. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return CinderRegistry.TALLBOY_DEATH.get();
    }

    @Override
    public SoundEvent getCelebrateSound() {
        return SoundEvents.PILLAGER_CELEBRATE;
    }

    /** Muffled by the mask. */
    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * (isDeadOrDying() ? 1f : 0.78f);
    }

    @Override
    protected float getSoundVolume() {
        return 2f;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(TallboyEntity::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, TallboyEntity::onMelee);
        if (ModList.get().isLoaded("irons_artifice")) TallboyBullets.register();
    }

    /** Bullets that were already on their way do nothing inside a savezone. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof TallboyEntity && event.getEntity() instanceof ServerPlayer player
                && GameManager.inSaveZone(player.server, player)) event.setCanceled(true);
    }
}
