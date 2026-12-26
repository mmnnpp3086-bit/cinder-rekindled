package local.cinder.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Map-wide directional sound: every tick it sits {@code offset} blocks in front of the camera, exactly in the
 * direction of its origin, so it can be heard from anywhere and keeps pointing at the origin while the
 * listener moves or turns. No distance attenuation.
 */
public class FollowingSound extends AbstractTickableSoundInstance {
    private final Vec3 origin;
    private final double offset;
    private final ClientLevel level;

    protected FollowingSound(SoundEvent sound, SoundSource source, Vec3 origin, double offset,
                           float volume, float pitch, long seed) {
        super(sound, source, RandomSource.create(seed));
        this.origin = origin;
        this.offset = offset;
        this.level = Minecraft.getInstance().level;
        this.volume = volume;
        this.pitch = pitch;
        this.attenuation = Attenuation.NONE;
        this.relative = false;
        this.looping = false;
        this.delay = 0;
        follow();
    }

    public static void play(SoundEvent sound, SoundSource source, double x, double y, double z,
                            float offset, float volume, float pitch, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        mc.getSoundManager().play(new FollowingSound(sound, source, new Vec3(x, y, z), offset, volume, pitch, seed));
    }

    @Override
    public void tick() {
        if (Minecraft.getInstance().level != level) {
            stop();
            return;
        }
        follow();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    protected final double distanceToOrigin() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(origin);
    }

    private void follow() {
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 dir = origin.subtract(ear);
        double len = dir.length();
        Vec3 at = len < 1.0E-3 ? ear : ear.add(dir.scale(Math.min(offset, len) / len));
        this.x = at.x;
        this.y = at.y;
        this.z = at.z;
    }
}
