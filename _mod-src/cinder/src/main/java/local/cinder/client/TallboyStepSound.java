package local.cinder.client;

import local.cinder.Cinder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A Tallboy's foot hitting the ground, audible up to 100 blocks away. Like {@link GuardBellSound} it is a dry and a
 * reverb track running together: with distance the step gets quieter, the dry track fades and the reverb builds up.
 */
public final class TallboyStepSound extends FollowingSound {
    private static final double MAX_RANGE = 100;
    private static final double FULL_VOLUME_DISTANCE = 6;
    private static final double SPEED_OF_SOUND = 343;
    /** Volume at the edge of the range, falling evenly in dB up to there. */
    private static final double VOLUME_AT_MAX_RANGE = 0.16;
    private static final double DRY_LOSS = 0.8;
    private static final double REVERB_NEAR = 0.08;
    private static final double REVERB_FAR = 1.0;

    // not registered, so clients and servers without them can still connect to each other
    private static final SoundEvent STEP = event("step");
    private static final SoundEvent STEP_REVERB = event("step_reverb");
    private static final SoundEvent STOMP = event("stomp");
    private static final SoundEvent STOMP_REVERB = event("stomp_reverb");

    private final boolean reverb;

    private TallboyStepSound(SoundEvent sound, boolean reverb, Vec3 origin, float pitch, long seed) {
        super(sound, SoundSource.HOSTILE, origin, 2.0, 1f, pitch, seed);
        this.reverb = reverb;
        updateVolume();
    }

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.tallboy." + name));
    }

    static void play(boolean stomp, Vec3 origin, float pitch, long seed) {
        TallboyStepSound dry = new TallboyStepSound(stomp ? STOMP : STEP, false, origin, pitch, seed);
        double distance = dry.distanceToOrigin();
        if (distance > MAX_RANGE) return;
        TallboyStepSound reverb = new TallboyStepSound(stomp ? STOMP_REVERB : STEP_REVERB, true, origin, pitch, seed);
        int delay = (int) Math.round(distance / SPEED_OF_SOUND * 20);
        for (TallboyStepSound sound : new TallboyStepSound[]{dry, reverb}) {
            if (delay > 1) Minecraft.getInstance().getSoundManager().playDelayed(sound, delay);
            else Minecraft.getInstance().getSoundManager().play(sound);
        }
    }

    @Override
    public void tick() {
        super.tick();
        updateVolume();
    }

    private void updateVolume() {
        double t = Mth.clamp((distanceToOrigin() - FULL_VOLUME_DISTANCE) / (MAX_RANGE - FULL_VOLUME_DISTANCE), 0, 1);
        double gain = Math.pow(VOLUME_AT_MAX_RANGE, t);
        volume = (float) (gain * (reverb ? Mth.lerp(Math.sqrt(t), REVERB_NEAR, REVERB_FAR) : 1 - DRY_LOSS * t));
    }
}
