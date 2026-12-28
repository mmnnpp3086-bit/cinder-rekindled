package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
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
import java.util.List;

/**
 * Pillager officer with a Black Powder Revolver. His left hand only leaves his back for two things: the horn that heals
 * all pillager mobs around him ({@link CommandantHornGoal}) and his one flare ({@link CommandantFlareGoal}).
 */
public class CommandantEntity extends AbstractIllager {
    public static final byte ACTION_NONE = 0, ACTION_HORN = 1, ACTION_FLARE = 2;
    private static final byte EVENT_SHOT = 100;
    /** What the horn heals besides everything that can join a raid. */
    private static final TagKey<EntityType<?>> PILLAGER_MOBS =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "pillager_mobs"));
    static final double HORN_RADIUS = 32;
    private static final float HORN_HEAL = 6;
    private static final int HORN_COOLDOWN = 45 * 20;
    /** Color of Instant Health. */
    private static final int HEAL_COLOR = 0xFFF82423;

    private static final EntityDataAccessor<Byte> ACTION = SynchedEntityData.defineId(CommandantEntity.class, EntityDataSerializers.BYTE);
    /** Game time at which the action began, so everybody sees the same moment of it. */
    private static final EntityDataAccessor<Long> ACTION_START = SynchedEntityData.defineId(CommandantEntity.class, EntityDataSerializers.LONG);

    private int hornCooldown;
    private boolean flareUsed;
    /** Client: 1 while the revolver is raised. */
    float aim, aimO;
    private long lastShot = Long.MIN_VALUE / 2;

    public CommandantEntity(EntityType<? extends CommandantEntity> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
        xpReward = 20;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.ATTACK_DAMAGE, 3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, ACTION_NONE);
        builder.define(ACTION_START, 0L);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));   // only on his way out, see CommandantFlareGoal
        goalSelector.addGoal(1, new CommandantFlareGoal(this));
        goalSelector.addGoal(2, new CommandantHornGoal(this));
        if (hasGun()) goalSelector.addGoal(3, CommandantGun.attackGoal(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 16f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true).setUnseenMemoryTicks(300));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, ArmoredVillagerEntity.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    private static boolean hasGun() {
        return net.neoforged.fml.ModList.get().isLoaded("irons_artifice");
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (hasGun() && getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, CommandantGun.gun());
        data = super.finalizeSpawn(level, difficulty, reason, data);
        setLeftHanded(false);                                  // his left hand stays behind his back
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
        if (hornCooldown > 0) hornCooldown--;
        if (getTarget() == null && tickCount % 40 == 0 && hasGun()) CommandantGun.topUp(this);
    }

    // ---------------------------------------------------------------- left hand

    public byte action() {
        return entityData.get(ACTION);
    }

    void setAction(byte action) {
        entityData.set(ACTION_START, level().getGameTime());
        entityData.set(ACTION, action);
    }

    float actionTicks(float partialTick) {
        return level().getGameTime() - entityData.get(ACTION_START) + partialTick;
    }

    // ---------------------------------------------------------------- horn

    boolean hornReady() {
        return hornCooldown <= 0;
    }

    private static boolean isPillagerMob(Entity entity) {
        return entity instanceof Raider || entity.getType().is(PILLAGER_MOBS);
    }

    /** Everyone the horn would do something for, himself included. */
    List<LivingEntity> hurtPillagers() {
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(HORN_RADIUS), other -> other.isAlive()
                && other.getHealth() < other.getMaxHealth() && isPillagerMob(other) && distanceToSqr(other) <= HORN_RADIUS * HORN_RADIUS);
    }

    /** As strong as asked for, which no level of Instant Health is, but it looks like it. */
    void blowHorn(List<LivingEntity> hurt) {
        hornCooldown = HORN_COOLDOWN;
        ServerLevel level = (ServerLevel) level();
        playSound(CinderRegistry.COMMANDANT_HORN.get(), 1, 1);
        playSound(CinderRegistry.COMMANDANT_HORN_FAR.get(), 1, 1);
        for (LivingEntity other : hurt) {
            other.heal(HORN_HEAL);
            double width = other.getBbWidth() * 0.4, height = other.getBbHeight() * 0.25;
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, HEAL_COLOR), other.getX(), other.getY(0.5), other.getZ(), 12, width, height, width, 1);
            level.sendParticles(ParticleTypes.HEART, other.getX(), other.getY(1) + 0.2, other.getZ(), 3, width, 0.15, width, 0);
        }
    }

    // ---------------------------------------------------------------- flare

    boolean hasFlare() {
        return !flareUsed;
    }

    /** Out of the launcher in his raised left hand. */
    void fireFlare() {
        flareUsed = true;
        Vec3 front = Vec3.directionFromRotation(0, yBodyRot), left = new Vec3(front.z, 0, -front.x);
        Vec3 muzzle = position().add(left.scale(0.42)).add(front.scale(0.23)).add(0, 2.29, 0);
        level().addFreshEntity(new CommandantFlareEntity(level(), muzzle));
        playSound(CinderRegistry.COMMANDANT_FLARE.get(), 1, 1);
        playSound(CinderRegistry.COMMANDANT_FLARE_FAR.get(), 1, 1);
        ((ServerLevel) level()).sendParticles(ParticleTypes.POOF, muzzle.x, muzzle.y, muzzle.z, 10, 0.08, 0.1, 0.08, 0.03);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FlareUsed", flareUsed);
        tag.putInt("HornCooldown", hornCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        flareUsed = tag.getBoolean("FlareUsed");
        hornCooldown = tag.getInt("HornCooldown");
    }

    // ---------------------------------------------------------------- revolver

    void shotFired() {
        level().broadcastEntityEvent(this, EVENT_SHOT);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHOT) lastShot = level().getGameTime();
        else super.handleEntityEvent(id);
    }

    /** Client: kick of the last shot, 0 to 1. */
    float recoil(float partialTick) {
        float seconds = (level().getGameTime() - lastShot + partialTick) / 20;
        return seconds < 0 || seconds > 1 ? 0 : Math.min(1, seconds / 0.05f) * (float) Math.exp(-9 * Math.max(0, seconds - 0.05f));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        aimO = aim;
        boolean raised = isAggressive() && action() == ACTION_NONE && !(hasGun() && CommandantGun.isReloading(this));
        aim = Mth.clamp(aim + (raised ? 0.125f : -0.1f), 0, 1);
    }

    // ---------------------------------------------------------------- body

    /** The hat is no part of his box. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(0.6, 0, 0.6).expandTowards(0, 1, 0);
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
        return action() == ACTION_HORN ? null : SoundEvents.PILLAGER_AMBIENT;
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

    /** An older, deeper voice. */
    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.85f;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CommandantEntity::onIncomingDamage);
        if (hasGun()) CommandantGun.register();
    }

    /** Bullets that were already on their way do nothing inside a savezone. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof CommandantEntity && event.getEntity() instanceof ServerPlayer player
                && GameManager.inSaveZone(player.server, player)) event.setCanceled(true);
    }
}
