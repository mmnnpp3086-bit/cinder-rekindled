package local.cinder.client;

import java.util.Arrays;
import java.util.Random;

/**
 * Which Ecological Succession strands are visible and how strongly (no Minecraft classes, so the preview tool
 * in tools/succession can run the exact same logic).
 *
 * <p>While the player is in the zone: the first {@link #FIRST} strands fade in quickly one after another,
 * then one every {@link #EARLY_INTERVAL} ticks until {@link #EARLY_UNTIL} ticks in the zone (about 10 strands
 * after 10 s), then one per {@link #INTERVAL} ticks, never more than {@link #CAP} at once. Every strand fades in
 * as a whole, lives {@link #LIFE_MIN}..{@link #LIFE_MAX} ticks and fades out again, freeing its place for another
 * one. Outside the zone no new strands come and all visible ones fade out.
 */
final class SuccessionStrandField {
    static final int FADE_IN = 60, FADE_OUT = 60;
    static final int LIFE_MIN = 900, LIFE_MAX = 1200;
    static final int CAP = 32;
    static final int FIRST = 5, FIRST_INTERVAL = 8;
    static final int EARLY_UNTIL = 200, EARLY_INTERVAL = 32;
    static final int INTERVAL = 20;
    /** A strand that just disappeared is not picked again for this many ticks, so the next one shows up elsewhere. */
    static final int REUSE_COOLDOWN = 200;

    private final int[] age, life, freedAt;
    private final Random random;
    private int tick, timeInZone, spawnTimer, spawnedSinceEntry;

    SuccessionStrandField(int count, Random random) {
        this.random = random;
        age = new int[count];
        life = new int[count];
        freedAt = new int[count];
        Arrays.fill(age, -1);
        Arrays.fill(freedAt, -REUSE_COOLDOWN);
    }

    void tick(boolean inZone) {
        tick++;
        if (inZone) {
            timeInZone++;
            if (--spawnTimer <= 0 && alive() < CAP && spawn()) {
                spawnedSinceEntry++;
                spawnTimer = spawnedSinceEntry < FIRST ? FIRST_INTERVAL : timeInZone < EARLY_UNTIL ? EARLY_INTERVAL : INTERVAL;
            }
        } else {
            timeInZone = 0;
            spawnedSinceEntry = 0;
            spawnTimer = 0;
            for (int i = 0; i < age.length; i++) {
                if (age[i] < 0) continue;
                // start fading out from the current strength (no jump)
                int fadeLeft = Math.round(alpha(i, 0.0f) * FADE_OUT);
                if (life[i] - age[i] > fadeLeft) life[i] = age[i] + fadeLeft;
            }
        }
        for (int i = 0; i < age.length; i++) {
            if (age[i] < 0) continue;
            if (++age[i] >= life[i]) {
                age[i] = -1;
                freedAt[i] = tick;
            }
        }
    }

    private boolean spawn() {
        int candidates = 0;
        for (int i = 0; i < age.length; i++) if (free(i)) candidates++;
        if (candidates == 0) return false;
        int pick = random.nextInt(candidates);
        for (int i = 0; i < age.length; i++) {
            if (!free(i) || pick-- > 0) continue;
            age[i] = 0;
            life[i] = LIFE_MIN + random.nextInt(LIFE_MAX - LIFE_MIN + 1);
            return true;
        }
        return false;
    }

    private boolean free(int i) {
        return age[i] < 0 && tick - freedAt[i] >= REUSE_COOLDOWN;
    }

    int alive() {
        int n = 0;
        for (int a : age) if (a >= 0) n++;
        return n;
    }

    /** 0..1 strength of strand i, interpolated within the current tick. */
    float alpha(int i, float partialTick) {
        if (age[i] < 0) return 0.0f;
        float a = age[i] + partialTick;
        float v = Math.min(1.0f, Math.min(a / FADE_IN, (life[i] - a) / FADE_OUT));
        return Math.max(0.0f, v);
    }

    boolean anyVisible() {
        for (int a : age) if (a >= 0) return true;
        return false;
    }

    void clear() {
        Arrays.fill(age, -1);
        Arrays.fill(freedAt, -REUSE_COOLDOWN);
        timeInZone = spawnTimer = spawnedSinceEntry = 0;
    }
}
