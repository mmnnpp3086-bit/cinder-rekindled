package local.cinderarms.client;

import local.cinderarms.ChargeShot;
import local.cinderarms.GunSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Aufladen der Gerät 06: 3 s Ansaugen, dann eine leisere Schleife, solange gehalten wird. Wie beim Shrieker laufen eine trockene Spur
 * und reiner Hall gleichzeitig; mit der Entfernung wird beides leiser und der dumpfe Hall übernimmt. Jeden Tick neu gerechnet.
 * Schuss oder Abbruch: trocken sofort aus, der Hall klingt kurz nach. Dateien aus tools/geraet_06/GenGeraet06Sounds.java.
 */
final class ChargeSound {
    private static final float VOLUME = 0.6f;
    /** Bis hier volle Lautstärke. */
    private static final double FULL_VOLUME_DISTANCE = 4;
    /** Lautstärke am Rand der Hörweite, dazwischen gleichmäßiger Abfall in dB; so viel verliert die trockene Spur dort zusätzlich. */
    private static final double VOLUME_AT_MAX_RANGE = 0.1, DRY_LOSS = 0.75;
    /** Hall direkt an der Waffe und am Rand der Hörweite. */
    private static final double REVERB_NEAR = 0.3, REVERB_FAR = 1.0;
    /** Die Schleife blendet über das Ende des Ansaugens ein. */
    private static final int HOLD_FROM_MS = ChargeShot.CHARGE_MS - 150, HOLD_FADE_MS = 300;
    /** Wer erst mitten im Aufladen dazukommt, hört den Anfang nicht noch einmal. */
    private static final int LATE_MS = 700;
    private static final int TAIL_TICKS = 9;

    private Track suck, suckReverb, hold, holdReverb;
    private boolean started;

    /** @param at Ort der Waffe, null = in der eigenen Hand */
    void update(Vec3 at, int elapsed) {
        if (!started) {
            started = true;
            if (elapsed < LATE_MS) {
                suck = play(GunSounds.CHARGE_SUCK, at, false, false);
                suckReverb = play(GunSounds.CHARGE_SUCK_REVERB, at, true, false);
            }
        }
        if (elapsed >= HOLD_FROM_MS && hold == null) {
            hold = play(GunSounds.CHARGE_HOLD, at, false, true);
            holdReverb = play(GunSounds.CHARGE_HOLD_REVERB, at, true, true);
        }
        float fade = Mth.clamp((elapsed - HOLD_FROM_MS) / (float) HOLD_FADE_MS, 0, 1);
        for (Track track : new Track[]{suck, suckReverb, hold, holdReverb}) {
            if (track == null) continue;
            track.at = at;
            if (track.isLooping()) track.level = fade;
        }
    }

    void end() {
        for (Track track : new Track[]{suck, hold}) if (track != null) Minecraft.getInstance().getSoundManager().stop(track);
        for (Track track : new Track[]{suckReverb, holdReverb}) if (track != null) track.tail = TAIL_TICKS;
        suck = suckReverb = hold = holdReverb = null;
    }

    /** Abgebrochen: die Luft entweicht wieder, lauter je voller. */
    static void hiss(Vec3 at, float charge) {
        float level = 0.45f + 0.55f * charge;
        play(GunSounds.CHARGE_RELEASE, at, false, false).level = level;
        play(GunSounds.CHARGE_RELEASE_REVERB, at, true, false).level = level;
    }

    private static Track play(Holder<SoundEvent> sound, Vec3 at, boolean reverb, boolean loop) {
        Track track = new Track(sound.value(), at, reverb, loop);
        Minecraft.getInstance().getSoundManager().play(track);
        return track;
    }

    private static final class Track extends AbstractTickableSoundInstance {
        private static final double OFFSET = 2;
        private final boolean reverb;
        private final ClientLevel level0 = Minecraft.getInstance().level;
        private Vec3 at;
        private float level = 1;
        /** Restliche Ticks beim Ausklingen, -1 = läuft. */
        private int tail = -1;

        Track(SoundEvent sound, Vec3 at, boolean reverb, boolean loop) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.at = at;
            this.reverb = reverb;
            this.looping = loop;
            this.delay = 0;
            this.attenuation = Attenuation.NONE;
            this.relative = at == null;
            if (loop) level = 0;
            follow();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level != level0 || tail == 0) {
                stop();
                return;
            }
            if (tail > 0) tail--;
            follow();
        }

        /** Richtung und Lautstärke von der Kamera aus, wie FollowingSound. */
        private void follow() {
            double distance = 0;
            if (!relative && at != null) {
                Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                Vec3 direction = at.subtract(ear);
                distance = direction.length();
                Vec3 pos = distance < 1.0E-3 ? ear : ear.add(direction.scale(Math.min(OFFSET, distance) / distance));
                this.x = pos.x;
                this.y = pos.y;
                this.z = pos.z;
            }
            if (distance > ChargeShot.SOUND_RANGE) {
                this.volume = 0;
                return;
            }
            double t = Mth.clamp((distance - FULL_VOLUME_DISTANCE) / (ChargeShot.SOUND_RANGE - FULL_VOLUME_DISTANCE), 0, 1);
            double gain = VOLUME * level * Math.pow(VOLUME_AT_MAX_RANGE, t) * (reverb ? Mth.lerp(Math.sqrt(t), REVERB_NEAR, REVERB_FAR) : 1 - DRY_LOSS * t);
            this.volume = (float) (tail < 0 ? gain : gain * Math.pow(0.7, TAIL_TICKS - tail) * tail / TAIL_TICKS);
        }
    }
}
