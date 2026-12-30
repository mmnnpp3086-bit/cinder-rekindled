package local.cinder;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import javax.annotation.Nullable;

/**
 * Pillager in a steel helmet with a bayoneted musket. Shoots from afar and keeps his distance; whoever gets close while the
 * musket is empty hears a whistle, then gets the bayonet, then the iron sword ({@link MusketeerGoal}).
 */
public class MusketeerEntity extends AbstractIllager {
    /** What he is doing, for the poses. */
    public static final byte STANCE_NONE = 0, STANCE_AIM = 1, STANCE_WHISTLE = 2, STANCE_CHARGE = 3, STANCE_THRUST = 4, STANCE_SWORD = 5;
    private static final byte EVENT_SHOT = 100;
    static final float BAYONET_DAMAGE = 10;

    private static final EntityDataAccessor<Byte> STANCE = SynchedEntityData.defineId(MusketeerEntity.class, EntityDataSerializers.BYTE);

    /** Client: how much of each {@link MusketeerModel} pose he is in. */
    final float[] pose = new float[MusketeerModel.POSES], poseO = new float[MusketeerModel.POSES];
    private long lastShot = Long.MIN_VALUE / 2;

    public MusketeerEntity(EntityType<? extends MusketeerEntity> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
        setDropChance(EquipmentSlot.OFFHAND, 0f);
        xpReward = 12;
        pose[0] = poseO[0] = 1;
    }

    /** The iron sword adds its 5 to the attack damage. */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 32)
                .add(Attributes.ARMOR, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.ATTACK_DAMAGE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STANCE, STANCE_NONE);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new FloatGoal(this));
        if (hasGun()) goalSelector.addGoal(2, new MusketeerGoal(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 16f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true).setUnseenMemoryTicks(300));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, ArmoredVillagerEntity.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    static boolean hasGun() {
        return net.neoforged.fml.ModList.get().isLoaded("irons_artifice");
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (hasGun() && getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, MusketeerGoal.gun());
        data = super.finalizeSpawn(level, difficulty, reason, data);
        setLeftHanded(false);                                  // his poses are for the right hand
        return data;
    }

    /** Nobody inside a savezone, asked again all the time by the goals. */
    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof ServerPlayer player && GameManager.inSaveZone(player.server, player)) return false;
        return super.canAttack(target);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (getTarget() == null && tickCount % 40 == 0 && hasGun()) MusketeerGoal.topUp(this);
    }

    public byte stance() {
        return entityData.get(STANCE);
    }

    void setStance(byte stance) {
        entityData.set(STANCE, stance);
    }

    void whistle() {
        playSound(CinderRegistry.MUSKETEER_WHISTLE.get(), 1, 1);
        playSound(CinderRegistry.MUSKETEER_WHISTLE_FAR.get(), 1, 1);
    }

    /** The full damage on every difficulty, before armor. */
    boolean stab(LivingEntity target) {
        float damage = BAYONET_DAMAGE;
        if (target instanceof Player) {                        // vanilla scales what mobs do to players, undone here
            if (level().getDifficulty() == Difficulty.HARD) damage /= 1.5f;
            else if (level().getDifficulty() == Difficulty.EASY) damage = (damage - 1) * 2;
        }
        target.invulnerableTime = 0;                           // his bullet may just have hit
        if (!target.hurt(damageSources().mobAttack(this), damage)) return false;
        Vec3 to = target.position().subtract(position());
        target.knockback(0.8, -to.x, -to.z);
        ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 8, 0.2, 0.2, 0.2, 0.2);
        return true;
    }

    // ---------------------------------------------------------------- client

    void shotFired() {
        level().broadcastEntityEvent(this, EVENT_SHOT);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHOT) lastShot = level().getGameTime();
        else super.handleEntityEvent(id);
    }

    /** Kick of the last shot, 0 to 1. */
    float recoil(float partialTick) {
        float seconds = (level().getGameTime() - lastShot + partialTick) / 20;
        return seconds < 0 || seconds > 1 ? 0 : Math.min(1, seconds / 0.05f) * (float) Math.exp(-8 * Math.max(0, seconds - 0.05f));
    }

    float reloadProgress(float partialTick) {
        return hasGun() ? MusketeerGoal.reloadProgress(this, partialTick) : 1;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        int now = switch (stance()) {
            case STANCE_AIM -> MusketeerModel.AIM;
            case STANCE_WHISTLE -> MusketeerModel.WHISTLE;
            case STANCE_CHARGE -> MusketeerModel.CHARGE;
            case STANCE_THRUST -> MusketeerModel.THRUST;
            case STANCE_SWORD -> MusketeerModel.SWORD;
            default -> hasGun() && MusketeerGoal.isReloading(this) ? MusketeerModel.RELOAD : MusketeerModel.LOW;
        };
        for (int i = 0; i < pose.length; i++) {
            poseO[i] = pose[i];
            pose[i] += ((i == now ? 1 : 0) - pose[i]) * (now == MusketeerModel.THRUST ? 0.7f : 0.35f);
        }
    }

    // ---------------------------------------------------------------- body

    /** The musket sticks out of his box. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.5, 0.5, 1.5);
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
        return SoundEvents.PILLAGER_DEATH;
    }

    @Override
    public SoundEvent getCelebrateSound() {
        return SoundEvents.PILLAGER_CELEBRATE;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(MusketeerEntity::onIncomingDamage);
        if (hasGun()) MusketeerGoal.register();
    }

    /** Bullets that were already on their way do nothing inside a savezone. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof MusketeerEntity && event.getEntity() instanceof ServerPlayer player
                && GameManager.inSaveZone(player.server, player)) event.setCanceled(true);
    }
}
