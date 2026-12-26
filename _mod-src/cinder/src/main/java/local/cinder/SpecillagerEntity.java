package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import javax.annotation.Nullable;

/**
 * Pillager with plate carrier, night vision and a scoped, suppressed Falli. Fires quick single shots on the move ({@link SpecillagerGunGoal}).
 * While angry he sidesteps whoever looks at him ({@link SpecillagerSidestep}), keeps his distance and flanks ({@link SpecillagerFlank}).
 * The first player to come close makes him eat his only chorus fruit and vanish ({@link SpecillagerChorusGoal}); badly hurt he runs,
 * and patches himself up once nobody follows, twice at most ({@link SpecillagerRetreatGoal}).
 */
public class SpecillagerEntity extends AbstractIllager {
    /** What his free hand does, for the arm pose. */
    public static final byte ACTION_NONE = 0, ACTION_EAT = 1, ACTION_HEAL = 2;
    static final int MAX_HEALS = 2;
    private static final double SPEED = 0.3225;
    static final float RETREAT_BELOW = 0.35f, HEAL_TO = 0.7f;

    private static final EntityDataAccessor<Byte> ACTION = SynchedEntityData.defineId(SpecillagerEntity.class, EntityDataSerializers.BYTE);
    /** His one chorus fruit, worn on the left hip until he eats it. */
    private static final EntityDataAccessor<Boolean> FRUIT = SynchedEntityData.defineId(SpecillagerEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int BELL_COOLDOWN = 200;

    private int heals;
    private long nextBell;
    final SpecillagerSidestep sidestep = new SpecillagerSidestep(this);
    /** Ticks he stays where he teleported to before he comes back. */
    int hiding;
    /** Client: 1 while the gun is carried lowered. */
    public float lowered = 1, loweredO = 1;

    public SpecillagerEntity(EntityType<? extends SpecillagerEntity> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
        setDropChance(EquipmentSlot.OFFHAND, 0f);
        xpReward = 15;
        moveControl = new SpecillagerSidestep.Moves(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.ATTACK_DAMAGE, 2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, ACTION_NONE);
        builder.define(FRUIT, true);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new SpecillagerChorusGoal(this));
        goalSelector.addGoal(1, new SpecillagerRetreatGoal(this));
        if (TallboyEntity.hasGuns()) goalSelector.addGoal(2, new SpecillagerGunGoal(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 16f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true).setUnseenMemoryTicks(600));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, ArmoredVillagerEntity.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (TallboyEntity.hasGuns() && getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, SpecillagerGunGoal.gun());
        data = super.finalizeSpawn(level, difficulty, reason, data);
        setLeftHanded(false);                                  // vanilla makes one in twenty left-handed, his poses are for the right
        return data;
    }

    /** Nobody inside a savezone, asked again all the time by the goals. */
    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof ServerPlayer player && GameManager.inSaveZone(player.server, player)) return false;
        return super.canAttack(target);
    }

    /** Rings the Tallboy's bell when he spots somebody. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        boolean idle = getTarget() == null;
        super.setTarget(target);
        if (!idle || getTarget() == null || level().isClientSide || level().getGameTime() < nextBell) return;
        nextBell = level().getGameTime() + BELL_COOLDOWN;
        playSound(CinderRegistry.TALLBOY_BELL.get(), 3.5f, 1);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (hiding > 0) hiding--;
        sidestep.watch();
        if (getTarget() == null && tickCount % 40 == 0 && TallboyEntity.hasGuns()) SpecillagerGunGoal.topUp(this);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        loweredO = lowered;
        lowered = Mth.clamp(lowered + (isAggressive() && action() == ACTION_NONE ? -0.2f : 0.2f), 0, 1);
    }

    // ---------------------------------------------------------------- free hand

    public boolean hasFruit() {
        return entityData.get(FRUIT);
    }

    void takeFruit() {
        entityData.set(FRUIT, false);
    }

    public byte action() {
        return entityData.get(ACTION);
    }

    /** Takes the item into his free hand, or puts it away with ACTION_NONE. */
    void setAction(byte action, ItemStack item) {
        entityData.set(ACTION, action);
        setItemSlot(EquipmentSlot.OFFHAND, item);
    }

    /** Crumbs in front of his mouth. */
    void eatEffects(ItemStack food) {
        Vec3 mouth = getEyePosition().add(0, -0.25, 0).add(Vec3.directionFromRotation(0, getYHeadRot()).scale(0.45));
        ((ServerLevel) level()).sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food), mouth.x, mouth.y, mouth.z, 5, 0.08, 0.05, 0.08, 0.04);
        playSound(SoundEvents.GENERIC_EAT, 0.6f + 0.4f * random.nextInt(2), 1 + (random.nextFloat() - random.nextFloat()) * 0.2f);
    }

    // ---------------------------------------------------------------- healing

    boolean wantsRetreat() {
        return heals < MAX_HEALS && isAlive() && getHealth() <= getMaxHealth() * RETREAT_BELOW;
    }

    void patchUp() {
        heals++;
        setHealth(Math.max(getHealth(), getMaxHealth() * HEAL_TO));
        ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY(1), getZ(), 4, 0.35, 0.2, 0.35, 0);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Heals", heals);
        tag.putBoolean("AteFruit", !hasFruit());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED);   // those from before he was slowed down
        heals = tag.getInt("Heals");
        entityData.set(FRUIT, !tag.getBoolean("AteFruit"));
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);     // saved in the middle of a bite
    }

    // ---------------------------------------------------------------- body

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

    /** Only his own boots, see nextStep. For Presence Footsteps the same is said in its locomotionmap.json. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {}

    /**
     * Boots and gear, once per step. Not in playStepSound: Presence Footsteps cancels Entity.walkingStepSound,
     * in singleplayer on the server side too, and then playStepSound is never called.
     */
    @Override
    protected float nextStep() {
        if (onGround()) {
            playSound(CinderRegistry.SPECILLAGER_STEP.get(), 0.7f, 0.92f + random.nextFloat() * 0.16f);
            playSound(CinderRegistry.SPECILLAGER_GEAR.get(), 0.75f, 0.92f + random.nextFloat() * 0.16f);
        }
        return super.nextStep();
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
    @Nullable
    protected SoundEvent getDeathSound() {
        return null;                                           // his radio is heard instead
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        SpecillagerRadio.dying(this, deathTime);
    }

    @Override
    public SoundEvent getCelebrateSound() {
        return SoundEvents.PILLAGER_CELEBRATE;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SpecillagerEntity::onIncomingDamage);
        if (TallboyEntity.hasGuns()) SpecillagerGunGoal.register();
    }

    /** Bullets that were already on their way do nothing inside a savezone. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof SpecillagerEntity && event.getEntity() instanceof ServerPlayer player
                && GameManager.inSaveZone(player.server, player)) event.setCanceled(true);
    }
}
