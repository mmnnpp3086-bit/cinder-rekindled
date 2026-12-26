package local.cinder.client;

import local.cinder.CinderRegistry;
import local.cinder.TallboyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;

/** Client side of the Tallboy: moves the stilts and makes everything that belongs to them, steps, squeaking, engine, smoke, bell. */
public final class TallboyClient {
    private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");

    private TallboyClient() {}

    /** Per entity, kept in {@link TallboyEntity#clientState}. */
    static final class State implements TallboyRig.World {
        final TallboyEntity mob;
        final TallboyRig rig = new TallboyRig();
        final TallboyRig.Pose pose = new TallboyRig.Pose();
        float spin, spinO;
        /** 1 while he carries the gun lowered, that is whenever he is not fighting. */
        float lower = 1, lowerO = 1;
        /** 0 in daylight, 1 in the dark. */
        float dark;
        private int stomps, nextPuff = 30, lastHit = -2;
        private Engine engine;

        State(TallboyEntity mob) {
            this.mob = mob;
            this.stomps = mob.stompCount();
        }

        /** Top of the first block at or below two blocks above the given height. */
        @Override
        public double ground(double x, double z, double near) {
            Level level = mob.level();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = Mth.floor(near + 2.1); y >= Mth.floor(near - 3); y--) {
                pos.set(Mth.floor(x), y, Mth.floor(z));
                VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
                if (shape.isEmpty()) continue;
                double top = y + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top <= near + 2.1) return top;
            }
            return near;
        }

        @Override
        public void lift(int foot, double x, double y, double z, boolean stomp) {
            if (stomp) play(CinderRegistry.TALLBOY_WINDUP.get(), x, y + 4, z, 2f, 1f);
            else play(CinderRegistry.TALLBOY_LIFT.get(), x, y + 3, z, 1.3f, 1f);
        }

        @Override
        public void land(int foot, double x, double y, double z, boolean stomp) {
            if (!mob.isSilent()) {
                TallboyStepSound.play(stomp, new Vec3(x, y, z), 0.95f + mob.getRandom().nextFloat() * 0.1f, mob.getRandom().nextLong());
            }
            if (foot == 1) play(CinderRegistry.TALLBOY_BELL.get(), x, y + 5, z, stomp ? 0.5f : 0.16f, 1f);
            Level level = mob.level();
            BlockPos pos = BlockPos.containing(x, y - 0.1, z);
            BlockState block = level.getBlockState(pos);
            if (block.getRenderShape() == RenderShape.INVISIBLE) return;
            BlockParticleOption chips = new BlockParticleOption(ParticleTypes.BLOCK, block).setPos(pos);
            RandomSource random = mob.getRandom();
            double spread = stomp ? 0.7 : 0.18;
            for (int i = stomp ? 45 : 9; i > 0; i--) {
                double dx = random.nextGaussian(), dz = random.nextGaussian();
                level.addParticle(chips, x + dx * spread, y + 0.05, z + dz * spread, dx * 0.12, stomp ? 0.35 : 0.12, dz * 0.12);
            }
            if (!stomp) return;
            for (int i = 0; i < 14; i++) {
                double angle = i * Math.PI / 7;
                level.addParticle(ParticleTypes.POOF, x + Math.cos(angle) * 0.4, y + 0.1, z + Math.sin(angle) * 0.4, Math.cos(angle) * 0.13, 0.01, Math.sin(angle) * 0.13);
            }
        }

        private void play(SoundEvent sound, double x, double y, double z, float volume, float pitch) {
            if (mob.isSilent()) return;
            pitch *= 0.95f + mob.getRandom().nextFloat() * 0.1f;
            mob.level().playLocalSound(x, y, z, sound, SoundSource.HOSTILE, volume, pitch, false);
        }

        private void tick() {
            if (mob.stompCount() != stomps) {
                stomps = mob.stompCount();
                Vec3 at = mob.stompPosition();
                // right after he came into view this would be an old one
                if (mob.tickCount > 5) rig.stomp(at.x, ground(at.x, at.z, at.y), at.z, this);
            }
            rig.tick(mob.getX(), mob.getY(), mob.getZ(), Math.toRadians(mob.yBodyRot), this);
            boolean walking = mob.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4 || Mth.lengthSquared(mob.getX() - mob.xo, mob.getZ() - mob.zo) > 1.0E-4;
            spinO = spin;
            spin += walking ? 0.17f : mob.isAggressive() ? 0.12f : 0.07f;
            lowerO = lower;
            boolean carried = !mob.isAggressive() && !(GUNS && TallboyGunPose.isReloading(mob));
            lower = Mth.clamp(lower + (carried ? 0.2f : -0.2f), 0, 1);
            if (mob.tickCount % 10 == 1) dark = 1 - Mth.clamp((mob.level().getMaxLocalRawBrightness(mob.blockPosition().above(5)) - 3) / 9f, 0, 1);
            smoke(walking);
            if (engine == null || engine.isStopped()) {
                engine = null;
                if (!mob.isSilent() && mob.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 30 * 30) {
                    engine = new Engine(mob);
                    Minecraft.getInstance().getSoundManager().play(engine);
                }
            }
        }

        /** Exhaust of the pressure tank: a thin trail, and every few seconds the valve opens. */
        private void smoke(boolean walking) {
            double yaw = Math.toRadians(mob.yBodyRot), left = 0.2, back = 0.62;
            double x = mob.getX() + Math.cos(yaw) * left + Math.sin(yaw) * back, z = mob.getZ() + Math.sin(yaw) * left - Math.cos(yaw) * back;
            double y = mob.getY() + 7.5;
            RandomSource random = mob.getRandom();
            Level level = mob.level();
            if (mob.tickCount % (walking ? 2 : 4) == 0) level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0.03, 0);
            if (--nextPuff > 0) return;
            nextPuff = (walking ? 32 : 70) + random.nextInt(25);
            for (int i = 0; i < 7; i++) {
                level.addParticle(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, x, y, z, random.nextGaussian() * 0.015, 0.06 + random.nextFloat() * 0.07, random.nextGaussian() * 0.015);
            }
            play(CinderRegistry.TALLBOY_PUFF.get(), x, y, z, 0.8f, 1f);
        }
    }

    static State state(TallboyEntity mob) {
        if (!(mob.clientState instanceof State)) mob.clientState = new State(mob);
        return (State) mob.clientState;
    }

    public static void tick(TallboyEntity mob) {
        if (mob.isAlive()) state(mob).tick();
    }

    /** The rider was hit, by something at this position if it is known. */
    public static void hit(TallboyEntity mob, @Nullable Vec3 from) {
        Vec3 way = from == null ? Vec3.ZERO : from.subtract(mob.position()).multiply(1, 0, 1).normalize();
        double yaw = Math.toRadians(mob.yBodyRot), ahead = way.z * Math.cos(yaw) - way.x * Math.sin(yaw), left = way.x * Math.cos(yaw) + way.z * Math.sin(yaw);
        if (way == Vec3.ZERO) ahead = 1;
        State state = state(mob);
        if (mob.tickCount - state.lastHit < 2) return; // one push for all pellets of a shotgun, otherwise they turn him upside down
        state.lastHit = mob.tickCount;
        state.rig.hit(ahead, left);
    }

    public static void event(TallboyEntity mob, byte id) {
        State state = state(mob);
        switch (id) {
            case TallboyEntity.EVENT_SHOT -> state.rig.kick(0);
            case TallboyEntity.EVENT_CHARGED_SHOT -> state.rig.kick(1);
            case TallboyEntity.EVENT_BELL -> {
                state.rig.ring(0.5);
                state.play(CinderRegistry.TALLBOY_BELL.get(), mob.getX(), mob.getY() + 5.3, mob.getZ(), 3.5f, 1f);
            }
            default -> {}
        }
    }

    /** Gears, piston and rumble of the backpack, follows him. */
    private static final class Engine extends AbstractTickableSoundInstance {
        private final TallboyEntity mob;

        Engine(TallboyEntity mob) {
            super(CinderRegistry.TALLBOY_ENGINE.get(), SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.mob = mob;
            looping = true;
            delay = 0;
            volume = 0.05f;
            follow();
        }

        private void follow() {
            x = mob.getX();
            y = mob.getY() + 5;
            z = mob.getZ();
        }

        @Override
        public void tick() {
            if (mob.isRemoved() || !mob.isAlive() || mob.isSilent()) {
                stop();
                return;
            }
            follow();
            boolean walking = Mth.lengthSquared(mob.getX() - mob.xo, mob.getZ() - mob.zo) > 1.0E-4;
            volume = Mth.lerp(0.1f, volume, walking ? 0.75f : 0.5f);
            pitch = Mth.lerp(0.06f, pitch, walking ? 1.12f : 0.94f);
        }
    }
}
