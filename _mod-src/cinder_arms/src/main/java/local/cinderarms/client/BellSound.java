package local.cinderarms.client;

import local.cinderarms.BellSounds;
import local.cinderarms.CinderArms;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Creates Desk Bell aus zwei gleichzeitig laufenden Spuren wie beim Shrieker (ShriekSound): trocken (bell/desk_bell,
 * Creates Sound in mono und lauter) und reiner Hall (bell/desk_bell_reverb, ca. 3 s Nachhall). Etwas mehr Hall als
 * beim Shrieker: ein Grundanteil ist schon direkt an der Glocke zu hören, und am Rand ist er lauter.
 */
public final class BellSound extends FollowingSound {
    /** Bis hier volle Lautstärke. */
    private static final double FULL_VOLUME_DISTANCE = 6;
    /** Lautstärke am Rand der Hörweite, dazwischen gleichmäßiger Abfall in dB. */
    private static final double VOLUME_AT_MAX_RANGE = 0.15;
    /** So viel verliert die trockene Spur am Rand der Hörweite zusätzlich. */
    private static final double DRY_LOSS = 0.5;
    /** Hall direkt an der Glocke und am Rand der Hörweite (Shrieker: 0 und 0.7). */
    private static final double REVERB_NEAR = 0.2;
    private static final double REVERB_FAR = 0.95;

    // Nicht registriert: so können alte Clients/Server weiter verbinden (kein Registry-Unterschied).
    private static final SoundEvent DRY = event("bell.desk");
    private static final SoundEvent REVERB = event("bell.desk_reverb");

    private final boolean reverb;

    private BellSound(boolean reverb, Vec3 origin, float pitch, long seed) {
        super(reverb ? REVERB : DRY, SoundSource.BLOCKS, origin, 2.0, 1.0f, pitch, seed);
        this.reverb = reverb;
        updateVolume();
    }

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, path));
    }

    /** True, wenn dieser Server die Glocke als BellPayload schickt. */
    public static boolean serverSendsBells() {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(local.cinderarms.BellPayload.TYPE);
    }

    public static void play(double x, double y, double z, float pitch, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 origin = new Vec3(x, y, z);
        mc.getSoundManager().play(new BellSound(false, origin, pitch, seed));
        mc.getSoundManager().play(new BellSound(true, origin, pitch, seed));
    }

    @Override
    public void tick() {
        super.tick();
        updateVolume();
    }

    private void updateVolume() {
        double distance = distanceToOrigin();
        if (distance > BellSounds.MAX_RANGE) {
            this.volume = 0;
            return;
        }
        double t = Mth.clamp((distance - FULL_VOLUME_DISTANCE) / (BellSounds.MAX_RANGE - FULL_VOLUME_DISTANCE), 0, 1);
        double gain = Math.pow(VOLUME_AT_MAX_RANGE, t);
        this.volume = (float) (gain * (reverb ? Mth.lerp(Math.sqrt(t), REVERB_NEAR, REVERB_FAR) : 1.0 - DRY_LOSS * t));
    }
}
