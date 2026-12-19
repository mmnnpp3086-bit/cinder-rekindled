package local.cinderarms.client;

import local.cinderarms.CinderArms;
import local.cinderarms.ShriekPayload;
import local.cinderarms.ShriekSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Schrei eines Sculk Shriekers aus zwei gleichzeitig laufenden Spuren: trocken (vanilla Datei) und reiner Hall
 * (shrieker/shriek_reverb_N). Beide werden mit der Entfernung leiser, der Hallanteil nimmt dabei zu.
 * Wird jeden Tick neu berechnet, ändert sich also stufenlos, wenn man sich bewegt.
 */
public final class ShriekSound extends FollowingSound {
    /** Bis hier volle Lautstärke und kein Hall. */
    private static final double FULL_VOLUME_DISTANCE = 8;
    /** Lautstärke am Rand der Hörweite (0.15 = ca. -16 dB), dazwischen gleichmäßiger Abfall in dB. */
    private static final double VOLUME_AT_MAX_RANGE = 0.15;
    /** Am Rand der Hörweite: so viel verliert die trockene Spur zusätzlich, so laut ist der Hall im Verhältnis. */
    private static final double DRY_LOSS = 0.45;
    private static final double REVERB_AMOUNT = 0.7;

    // Nicht registriert: so können alte Clients/Server weiter verbinden (kein Registry-Unterschied).
    private static final SoundEvent DRY = event("shrieker.shriek");
    private static final SoundEvent REVERB = event("shrieker.shriek_reverb");

    private final boolean reverb;

    private ShriekSound(boolean reverb, Vec3 origin, float pitch, long seed) {
        super(reverb ? REVERB : DRY, SoundSource.BLOCKS, origin, 2.0, 1.0f, pitch, seed);
        this.reverb = reverb;
        updateVolume();
    }

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, path));
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ShriekSound::onPlaySound);
    }

    public static void play(double x, double y, double z, float pitch, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 origin = new Vec3(x, y, z);
        // Gleicher Seed: beide Spuren wählen dieselbe der 5 Varianten.
        mc.getSoundManager().play(new ShriekSound(false, origin, pitch, seed));
        mc.getSoundManager().play(new ShriekSound(true, origin, pitch, seed));
    }

    @Override
    public void tick() {
        super.tick();
        updateVolume();
    }

    private void updateVolume() {
        double t = Mth.clamp((distanceToOrigin() - FULL_VOLUME_DISTANCE) / (ShriekSounds.MAX_RANGE - FULL_VOLUME_DISTANCE), 0, 1);
        double gain = Math.pow(VOLUME_AT_MAX_RANGE, t);
        this.volume = (float) (gain * (reverb ? REVERB_AMOUNT * Math.sqrt(t) : 1.0 - DRY_LOSS * t));
    }

    /** Vanilla Schrei eines echten Shriekers stumm schalten, wenn der Server unseren schickt. /playsound bleibt. */
    private static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null || !sound.getLocation().equals(SoundEvents.SCULK_SHRIEKER_SHRIEK.getLocation())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.getConnection() == null || !mc.getConnection().hasChannel(ShriekPayload.TYPE)) return;
        Vec3 pos = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        if (mc.gameRenderer.getMainCamera().getPosition().distanceTo(pos) > ShriekSounds.MAX_RANGE) return;
        if (mc.level.getBlockState(BlockPos.containing(pos)).is(Blocks.SCULK_SHRIEKER)) event.setSound(null);
    }
}