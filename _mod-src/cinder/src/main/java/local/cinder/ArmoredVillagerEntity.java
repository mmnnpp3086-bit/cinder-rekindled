package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Armored team guard with an Iron's Artifice gun, one entity type per team (Easy NPC's Doppler picks looks by type).
 * Shoots players and guards of other teams and hostile mobs; never its own team, and nobody inside a savezone.
 * The gray one has no team: it only shoots monsters and whoever attacks it.
 * Players without a team are left alone until they attack. Stays around the spot where it was spawned, or right
 * next to its candle holder ({@link GuardHolderBlock}) if it came with a contract.
 */
public class ArmoredVillagerEntity extends PathfinderMob {
    private static final int HOME_RADIUS = 12;
    /** Contract guards chase enemies this far from their candle holder. */
    private static final int CHASE_RADIUS = 32;
    private static final int EMERALDS = 3;

    @Nullable
    private CinderTeam team;
    /** Candle holder this guard belongs to, null for one from a spawn egg. */
    @Nullable
    private BlockPos holder;
    private long nextBell;
    /** Next game time for a shout at a new enemy. */
    private long nextShout;

    public ArmoredVillagerEntity(EntityType<? extends ArmoredVillagerEntity> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.ATTACK_DAMAGE, 2);
    }

    /** Null for the neutral gray one. */
    @Nullable
    public CinderTeam cinderTeam() {
        if (team == null) {
            for (Map.Entry<CinderTeam, ? extends java.util.function.Supplier<EntityType<ArmoredVillagerEntity>>> e
                    : CinderRegistry.ARMORED_VILLAGERS.entrySet()) {
                if (e.getValue().get() == getType()) team = e.getKey();
            }
        }
        return team;
    }

    /** Scoreboard team of its colour, so vanilla targeting treats team mates as allies. */
    @Nullable
    @Override
    public PlayerTeam getTeam() {
        CinderTeam own = cinderTeam();
        return own == null ? super.getTeam() : level().getScoreboard().getPlayerTeam(own.teamName);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        if (hasGuns()) goalSelector.addGoal(2, GuardGun.attackGoal(this));
        goalSelector.addGoal(5, new GuardPostGoal(this));
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return holder == null && super.canUse();
            }
        });
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return holder == null && super.canUse();
            }
        });
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 12f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            protected void alertOther(Mob other, LivingEntity attacker) {
                if (other instanceof ArmoredVillagerEntity guard && guard.cinderTeam() == cinderTeam()) super.alertOther(other, attacker);
            }
        }.setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> cinderTeam() != null && CinderTeam.of((Player) p) != null));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ArmoredVillagerEntity.class, 10, true, false,
                g -> cinderTeam() != null && ((ArmoredVillagerEntity) g).cinderTeam() != null));
        // endermen, zombified piglins etc. only when they started it
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                m -> m instanceof Enemy && !(m instanceof NeutralMob)));
    }

    /** Also asked every tick by the gun goal, so it stops firing once the target walks into a savezone. */
    @Override
    public boolean canAttack(LivingEntity target) {
        if (isAlliedTo(target)) return false;
        if (holder != null && target.position().distanceToSqr(holder.getCenter()) > CHASE_RADIUS * CHASE_RADIUS) return false;
        if (target instanceof ServerPlayer player && GameManager.inSaveZone(player.server, player)) return false;
        return super.canAttack(target);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (hasGuns() && getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, GuardGun.defaultGun());
        if (holder == null) restrictTo(blockPosition(), HOME_RADIUS);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    // ---------------------------------------------------------------- candle holder

    @Nullable
    BlockPos holder() {
        return holder;
    }

    void setHolder(BlockPos pos) {
        holder = pos.immutable();
        restrictTo(holder, CHASE_RADIUS);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        if (holder != null && tickCount % 40 == 0 && level.isLoaded(holder)
                && !(level.getBlockEntity(holder) instanceof GuardHolderBlockEntity be && be.isGuard(getUUID()))) {
            // holder gone, or it already replaced this guard
            GuardHolderBlockEntity.dismiss(level, this);
            return;
        }
        ringBell(level);
    }

    /** Alarm for the own team while fighting a player of another team; guards of one holder take turns. */
    private void ringBell(ServerLevel level) {
        CinderTeam own = cinderTeam();
        if (own == null || !(getTarget() instanceof Player enemy)) return;
        CinderTeam other = CinderTeam.of(enemy);
        if (other == null || other == own) return;
        GuardHolderBlockEntity post = holder != null && level.isLoaded(holder)
                && level.getBlockEntity(holder) instanceof GuardHolderBlockEntity be ? be : null;
        long now = level.getGameTime();
        if (now < (post != null ? post.nextBell : nextBell)) return;
        nextBell = now + GuardAlarm.INTERVAL;
        if (post != null) post.nextBell = nextBell;
        GuardAlarm.ring(level, getEyePosition(), own);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (dead && holder != null && level() instanceof ServerLevel level
                && level.getBlockEntity(holder) instanceof GuardHolderBlockEntity be) {
            be.onGuardDeath(level, getUUID());
        }
    }

    /** Emeralds for killing a guard, but never for its own team. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        Entity killer = source.getEntity() instanceof Player ? source.getEntity() : getKillCredit();
        if (killer instanceof Player player && (cinderTeam() == null || CinderTeam.of(player) != cinderTeam())) {
            spawnAtLocation(new ItemStack(Items.EMERALD, EMERALDS));
        }
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return holder == null && super.canChangeDimensions(from, to);
    }

    static boolean hasGuns() {
        return ModList.get().isLoaded("irons_artifice");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (holder != null) tag.put("Holder", NbtUtils.writeBlockPos(holder));
        else if (hasRestriction()) tag.put("Home", NbtUtils.writeBlockPos(getRestrictCenter()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        NbtUtils.readBlockPos(tag, "Home").ifPresent((BlockPos home) -> restrictTo(home, HOME_RADIUS));
        NbtUtils.readBlockPos(tag, "Holder").ifPresent(this::setHolder);
        if (hasGuns() && GuardGun.isOldGun(getMainHandItem())) setItemSlot(EquipmentSlot.MAINHAND, GuardGun.defaultGun());
    }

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
        return getTarget() != null ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_AMBIENT;
    }

    /** Angry villager shout when it spots an enemy. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        boolean idle = getTarget() == null;
        super.setTarget(target);
        if (!idle || getTarget() == null || level().isClientSide || level().getGameTime() < nextShout) return;
        nextShout = level().getGameTime() + 100;
        shout(SoundEvents.VILLAGER_NO);
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        shout(SoundEvents.VILLAGER_CELEBRATE);
        return super.killedEntity(level, victim);
    }

    /** One voice line now, the next idle sound waits its full interval again. */
    void shout(SoundEvent sound) {
        ambientSoundTime = -getAmbientSoundInterval();
        playSound(sound, getSoundVolume(), getVoicePitch());
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ArmoredVillagerEntity::onIncomingDamage);
    }

    /** No friendly fire between a guard and its team (creative players can still remove it), no hits into savezones. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker == null || attacker == victim) return;
        if (attacker instanceof ArmoredVillagerEntity guard) {
            if (guard.isAlliedTo(victim)
                    || victim instanceof ServerPlayer player && GameManager.inSaveZone(player.server, player)) {
                event.setCanceled(true);
            }
        } else if (victim instanceof ArmoredVillagerEntity guard && attacker instanceof Player player
                && !player.isCreative() && guard.isAlliedTo(player)) {
            event.setCanceled(true);
        }
    }
}
