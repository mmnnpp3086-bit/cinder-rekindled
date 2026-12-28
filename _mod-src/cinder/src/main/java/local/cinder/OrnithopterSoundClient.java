package local.cinder;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Plays each ornithopter as one loop per distance stage. All loops are the same flight, run in step and are blended by distance.
 * The volume follows {@link #LEVELS} and not Minecraft's attenuation, the pitch follows the approach speed (doppler).
 */
public final class OrnithopterSoundClient {
    /** Ticks without news from the server until a source fades out. */
    static final int TIMEOUT = 60;
    /** Loudness by distance: {blocks, dB}. */
    private static final double[][] LEVELS = {{1, 0}, {8, 0}, {50, -3}, {200, -5.5}, {500, -7.5}, {1000, -9.5}, {2000, -13}, {3000, -18}};
    private static final double SPEED_OF_SOUND = 343;
    /** Farther sources play this many blocks in front of the ear, which only sets their direction. */
    private static final double EAR_DISTANCE = 4;
    private static final int FADE_TICKS = 20;

    private static final Map<Long, Flight> FLIGHTS = new HashMap<>();

    private OrnithopterSoundClient() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    static boolean holds(Item item) {
        var player = Minecraft.getInstance().player;
        return player != null && player.getMainHandItem().is(item);
    }

    static void receive(OrnithopterSounds.Payload p) {
        Flight flight = FLIGHTS.get(p.id());
        if (!p.playing()) {
            if (flight != null) flight.ending = true;
        } else if (flight == null) {
            FLIGHTS.put(p.id(), new Flight(new Vec3(p.x(), p.y(), p.z())));
        } else {
            flight.target = new Vec3(p.x(), p.y(), p.z());
            flight.age = 0;
            flight.ending = false;
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (FLIGHTS.isEmpty() || mc.isPaused()) return;
        FLIGHTS.values().removeIf(flight -> {
            boolean done = mc.level != flight.level || flight.tick(mc);
            if (done) flight.stop();
            return done;
        });
    }

    /** Volume by distance, 0 to 1. */
    static double level(double distance) {
        double d = Math.log10(Math.max(1, distance));
        for (int i = 1; i < LEVELS.length; i++) {
            double to = Math.log10(LEVELS[i][0]);
            if (d <= to) {
                double from = Math.log10(LEVELS[i - 1][0]);
                return Math.pow(10, Mth.lerp((d - from) / (to - from), LEVELS[i - 1][1], LEVELS[i][1]) / 20);
            }
        }
        return Math.pow(10, LEVELS[LEVELS.length - 1][1] / 20);
    }

    /** Share of a stage: equal-power blend of the two stages around this distance. */
    static double share(int stage, double distance) {
        double off = Math.abs(position(distance) - stage);
        return off < 1 ? Math.cos(off * Math.PI / 2) : 0;
    }

    /** Distance as a stage number, 1.5 is halfway between the second and the third stage. */
    private static double position(double distance) {
        double[] at = OrnithopterSounds.STAGE_DISTANCES;
        if (distance <= at[0]) return 0;
        for (int i = 1; i < at.length; i++) {
            if (distance < at[i]) return i - 1 + Math.log(distance / at[i - 1]) / Math.log(at[i] / at[i - 1]);
        }
        return at.length - 1;
    }

    private static final class Flight {
        final ClientLevel level = Minecraft.getInstance().level;
        Vec3 target;
        Vec3 at;
        int age;
        boolean ending;
        private double fade;
        private double lastDistance = -1;
        private double pitch = 1;
        private int restart;
        private Loop[] loops = {};

        Flight(Vec3 at) {
            this.target = at;
            this.at = at;
        }

        /** Returns true when the sound has faded out. */
        boolean tick(Minecraft mc) {
            if (++age > TIMEOUT) ending = true;
            fade = Mth.clamp(fade + (ending ? -1.0 : 1.0) / FADE_TICKS, 0, 1);
            if (ending && fade == 0) return true;

            at = at.distanceToSqr(target) > 64 * 64 ? target : at.lerp(target, 0.35);
            Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 path = at.subtract(ear);
            double distance = path.length();
            double closing = lastDistance < 0 ? 0 : Mth.clamp((lastDistance - distance) * 20, -60, 60);     // teleports are no flight
            lastDistance = distance;
            pitch = Mth.lerp(0.12, pitch, SPEED_OF_SOUND / (SPEED_OF_SOUND - closing));

            Vec3 from = distance <= EAR_DISTANCE ? at : ear.add(path.scale(EAR_DISTANCE / distance));
            double volume = level(distance) * fade;
            keepPlaying(mc);
            for (int i = 0; i < loops.length; i++) loops[i].set(from, (float) (volume * share(i, distance)), (float) pitch);
            return false;
        }

        /** Starts all loops together, also again after the sound engine was reloaded. */
        private void keepPlaying(Minecraft mc) {
            if (restart > 0) {
                restart--;
                return;
            }
            boolean playing = loops.length > 0;
            for (Loop loop : loops) playing &= mc.getSoundManager().isActive(loop);
            if (playing) return;
            stop();
            loops = CinderRegistry.ORNITHOPTER_LOOPS.stream().map(sound -> new Loop(sound.get())).toArray(Loop[]::new);
            for (Loop loop : loops) mc.getSoundManager().play(loop);
            restart = 40;
        }

        void stop() {
            for (Loop loop : loops) loop.end();
        }
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        Loop(SoundEvent sound) {
            super(sound, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0;
            attenuation = Attenuation.NONE;
        }

        void set(Vec3 at, float volume, float pitch) {
            x = at.x;
            y = at.y;
            z = at.z;
            this.volume = volume;
            this.pitch = pitch;
        }

        void end() {
            stop();
        }

        @Override
        public void tick() {}

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
