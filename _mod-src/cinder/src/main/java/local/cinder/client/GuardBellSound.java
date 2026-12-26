package local.cinder.client;

import local.cinder.Cinder;
import local.cinder.GuardAlarm;
import local.cinder.GuardBellPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The guard's alarm bell as two tracks running together: the dry village bell and pure reverb. With distance the
 * bell gets quieter, the dry track fades first, and the sound arrives later (343 blocks per second).
 */
public final class GuardBellSound extends FollowingSound {
    private static final double SPEED_OF_SOUND = 343;
    private static final double FULL_VOLUME_DISTANCE = 16;
    /** Volume at the edge of the range, falling evenly in dB up to there. */
    private static final double VOLUME_AT_MAX_RANGE = 0.12;
    private static final double DRY_LOSS = 0.85;
    private static final double REVERB_NEAR = 0.15;
    private static final double REVERB_FAR = 1.0;

    // not registered, so clients and servers without them can still connect to each other
    private static final SoundEvent DRY = event("guard.bell");
    private static final SoundEvent REVERB = event("guard.bell_reverb");

    private final boolean reverb;

    private GuardBellSound(boolean reverb, Vec3 origin, float pitch, long seed) {
        super(reverb ? REVERB : DRY, SoundSource.BLOCKS, origin, 2.0, 1f, pitch, seed);
        this.reverb = reverb;
        updateVolume();
    }

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, path));
    }

    public static void play(GuardBellPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 origin = new Vec3(p.x(), p.y(), p.z());
        GuardBellSound dry = new GuardBellSound(false, origin, p.pitch(), p.seed());
        GuardBellSound reverb = new GuardBellSound(true, origin, p.pitch(), p.seed());
        int delay = (int) Math.round(dry.distanceToOrigin() / SPEED_OF_SOUND * 20);
        for (GuardBellSound sound : new GuardBellSound[]{dry, reverb}) {
            if (delay > 1) mc.getSoundManager().playDelayed(sound, delay);
            else mc.getSoundManager().play(sound);
        }
    }

    @Override
    public void tick() {
        super.tick();
        updateVolume();
    }

    private void updateVolume() {
        double t = Mth.clamp((distanceToOrigin() - FULL_VOLUME_DISTANCE) / (GuardAlarm.MAX_RANGE - FULL_VOLUME_DISTANCE), 0, 1);
        double gain = Math.pow(VOLUME_AT_MAX_RANGE, t);
        volume = (float) (gain * (reverb ? Mth.lerp(Math.sqrt(t), REVERB_NEAR, REVERB_FAR) : 1 - DRY_LOSS * t));
    }
}
