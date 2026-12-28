package local.cinder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Signal flare of the {@link CommandantEntity}: shoots up 64 blocks, then glides down burning for 30 seconds, never lower than
 * 8 blocks above the ground. Its way only depends on its age, so clients move it on their own ({@link #positionAt}).
 */
public class CommandantFlareEntity extends Entity {
    static final int RISE_TICKS = 70, GLIDE_TICKS = 600, LIFE = RISE_TICKS + GLIDE_TICKS;
    private static final double HEIGHT = 64, ABOVE_GROUND = 8;
    /** It ends a little above the lowest height it may have, if the ground is level. */
    private static final double SINKS = HEIGHT - ABOVE_GROUND - 2;
    private static final double SWAY = 1.4, WIND = 6;
    /** The ground under the rest of its way is looked at every this many ticks, in steps of this many ticks. */
    private static final int LOOK_EVERY = 10, LOOK_STEP = 5;
    private static final double VIEW_DISTANCE = 512;

    private static final EntityDataAccessor<Vector3f> ORIGIN = SynchedEntityData.defineId(CommandantFlareEntity.class, EntityDataSerializers.VECTOR3);
    /** Game time at which it was fired. */
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(CommandantFlareEntity.class, EntityDataSerializers.LONG);
    /** Lowest height it may have from now on, so it stays up until it has passed what stands in its way. */
    private static final EntityDataAccessor<Float> FLOOR = SynchedEntityData.defineId(CommandantFlareEntity.class, EntityDataSerializers.FLOAT);
    private static final float NO_FLOOR = -10000;

    /** The floor as used: it sinks smoothly instead of in steps. */
    private float floor = NO_FLOOR;

    public CommandantFlareEntity(EntityType<? extends CommandantFlareEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        entityData.set(START, level.getGameTime());
    }

    CommandantFlareEntity(Level level, Vec3 from) {
        this(CinderRegistry.COMMANDANT_FLARE_ENTITY.get(), level);
        setPos(from);
        entityData.set(ORIGIN, from.toVector3f());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ORIGIN, new Vector3f());
        builder.define(START, 0L);
        builder.define(FLOOR, NO_FLOOR);
    }

    float age(float partialTick) {
        return level().getGameTime() - entityData.get(START) + partialTick;
    }

    /** Fast up and slower and slower, then steadily down, swaying in a light wind. */
    private Vec3 positionAt(float age, float floor) {
        Vector3f origin = entityData.get(ORIGIN);
        double up = Mth.clamp(age / RISE_TICKS, 0, 1), y = origin.y + HEIGHT * (1 - Math.pow(1 - up, 2.2));
        if (age <= RISE_TICKS) return new Vec3(origin.x, y, origin.z);
        Vec3 drift = drift(age);
        return new Vec3(origin.x + drift.x, Math.max(y - SINKS * sunk(age) / (GLIDE_TICKS - 20), floor), origin.z + drift.z);
    }

    /** Ticks of sinking at full speed, which it reaches after two seconds. */
    private static double sunk(float age) {
        double glide = age - RISE_TICKS;
        return glide < 40 ? glide * glide / 80 : glide - 20;
    }

    private Vec3 drift(float age) {
        double glide = age - RISE_TICKS, blown = WIND * sunk(age) / GLIDE_TICKS, sway = SWAY * Math.min(1, glide / 80);
        double wind = (getUUID().getLeastSignificantBits() & 255) / 256.0 * Mth.TWO_PI;
        return new Vec3(Math.cos(wind) * blown + Math.sin(glide * 0.045) * sway, 0, Math.sin(wind) * blown + Math.sin(glide * 0.031) * sway);
    }

    @Override
    public void tick() {
        super.tick();
        float age = age(0);
        if (level().isClientSide) {
            moveFloor(0.6f);
            setPos(positionAt(age, floor));
            if (age < LIFE) CommandantClient.flareTick(this, age);
            return;
        }
        if (age >= LIFE) {
            discard();
            return;
        }
        if (entityData.get(ORIGIN).equals(0, 0, 0)) entityData.set(ORIGIN, position().toVector3f());   // summoned
        if (age >= RISE_TICKS - LOOK_EVERY && tickCount % LOOK_EVERY == 0) {
            float lowest = lowest(age);
            if (lowest != entityData.get(FLOOR)) entityData.set(FLOOR, lowest);
        }
        moveFloor(1000);
        setPos(positionAt(age, floor));
    }

    private void moveFloor(float up) {
        float target = entityData.get(FLOOR);
        floor = floor == NO_FLOOR ? target : floor + Mth.clamp(target - floor, -0.2f, up);
    }

    /** 8 blocks above the highest ground on the rest of its way. */
    private float lowest(float age) {
        Vector3f origin = entityData.get(ORIGIN);
        int top = level().getMinBuildHeight();
        for (float at = Math.max(age, RISE_TICKS); at <= LIFE; at += LOOK_STEP) {
            Vec3 drift = drift(at);
            for (int corner = 0; corner < 4; corner++) {
                int x = Mth.floor(origin.x + drift.x + (corner & 1) * 2 - 1), z = Mth.floor(origin.z + drift.z + (corner & 2) - 1);
                if (level().hasChunk(x >> 4, z >> 4)) top = Math.max(top, level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
            }
        }
        return (float) (top + ABOVE_GROUND);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        Vector3f origin = entityData.get(ORIGIN);
        tag.putInt("Age", (int) age(0));
        tag.putFloat("OriginX", origin.x);
        tag.putFloat("OriginY", origin.y);
        tag.putFloat("OriginZ", origin.z);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(START, level().getGameTime() - tag.getInt("Age"));
        entityData.set(ORIGIN, new Vector3f(tag.getFloat("OriginX"), tag.getFloat("OriginY"), tag.getFloat("OriginZ")));
    }

    // ---------------------------------------------------------------- nothing touches it

    /** Clients know the way themselves. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override
    public void lerpMotion(double x, double y, double z) {}

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < VIEW_DISTANCE * VIEW_DISTANCE;
    }

    /** The glow is much bigger than the flare. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(5);
    }
}
