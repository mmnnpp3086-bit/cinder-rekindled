import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Synthesizes every sound of the Gerät 06, no recordings involved:
 * shot (compressed air released with a metal bolt that clacks and flies away, three charge stages, distance tiers, suppressed version = only the dull push of air, no metal at all),
 * the stock that is pulled out when equipping
 * and charging (air drawn in for 3 s, hold loop, hiss when aborted; each dry and as pure reverb, mixed by client/ChargeSound).
 * Usage (from _mod-src/cinder_arms): java tools/geraet_06/GenGeraet06Sounds.java path/to/ffmpeg src/main/resources/assets/cinder_arms/sounds tools/geraet_06 [name pattern, writes only matching files]
 */
public class GenGeraet06Sounds {
    static final int SR = 48000;
    static String ffmpeg, only = ".*"; static Path out, demo;
    static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    static final List<Future<?>> JOBS = new ArrayList<>();

    static int n(double seconds) { return (int) Math.round(seconds * SR); }
    static double db(double d) { return Math.pow(10, d / 20); }
    static double clamp(double x) { return Math.max(0, Math.min(1, x)); }
    static double lerp(double t, double a, double b) { return a + (b - a) * t; }
    /** exponential sweep */
    static double exp(double t, double a, double b) { return a * Math.pow(b / a, clamp(t)); }

    /** State variable filter, cutoff may move with every sample. */
    static class Filter {
        double a, b;
        double low, band, high;
        void run(double x, double cutoff, double q) {
            double g = Math.tan(Math.PI * Math.min(cutoff, SR * 0.45) / SR), k = 1 / q;
            double v1 = (a + g * (x - b)) / (1 + g * (g + k)), v2 = b + g * v1;
            a = 2 * v1 - a; b = 2 * v2 - b;
            low = v2; band = v1 * k; high = x - k * v1 - v2;
        }
    }
    static double[] lowpass(double[] x, double cutoff) {
        double[] y = x.clone();
        for (int pass = 0; pass < 2; pass++) { Filter f = new Filter(); for (int i = 0; i < y.length; i++) { f.run(y[i], cutoff, 0.6); y[i] = f.low; } }
        return y;
    }
    static double[] highpass(double[] x, double cutoff) {
        double[] y = new double[x.length]; Filter f = new Filter();
        for (int i = 0; i < y.length; i++) { f.run(x[i], cutoff, 0.7); y[i] = f.high; }
        return y;
    }

    // ---- shot ----

    /** @param p charge 0 to 1 */
    static double[] shot(double p) {
        Random r = new Random(606);
        double hiss = 0.10 + 0.30 * p, length = 0.95 + 0.9 * p;
        double[] y = new double[n(length)];
        Filter air = new Filter(), rush = new Filter(), body = new Filter(), crack = new Filter();
        double thump = 0;
        double[] modes = {760, 1390, 2270, 3310, 4870, 6900}, taus = {0.030, 0.026, 0.020, 0.016, 0.011, 0.007};
        double[] ring = {1, 1.483, 2.117, 2.79}, ringAmp = {1, 0.62, 0.4, 0.22}, ringPhase = new double[4];
        for (int i = 0; i < y.length; i++) {
            double t = i / (double) SR, noise = r.nextGaussian() * 0.33;
            // the valve bangs open: a hard click and a push of low pressure
            crack.run(noise, 2600, 0.5);
            double v = crack.high * 2.6 * Math.exp(-t / 0.0035);
            thump += 2 * Math.PI * exp(t / 0.12, 175 - 25 * p, 42) / SR;
            v += Math.sin(thump) * (1.0 + 0.35 * p) * Math.exp(-t / (0.055 + 0.045 * p)) * clamp(t / 0.0012);
            body.run(noise, exp(t / 0.1, 1100, 260), 0.8);
            v += body.low * 3.2 * Math.exp(-t / (0.040 + 0.02 * p));
            // the air rushes out: broad at first, then a falling hiss
            rush.run(noise, exp(t / 0.09, 9000, 1500), 0.6);
            v += rush.low * 2.0 * Math.exp(-t / (0.034 + 0.016 * p));
            air.run(noise, exp(t / (3.2 * hiss), 5200 + 900 * p, 1250), 0.9);
            v += air.band * (1.15 + 0.5 * p) * Math.exp(-t / hiss) * clamp(t / 0.004) * clamp((length - t) / 0.08);
            // the bolt: hits the stop, bounces once
            for (int m = 0; m < modes.length; m++) {
                v += clack(t - 0.004, modes[m], taus[m]) * 0.24 + clack(t - 0.052, modes[m] * 1.06, taus[m] * 0.8) * 0.11;
            }
            // ... and flies off, tumbling, its pitch falls while it gets away
            double s = t - 0.028;
            if (s > 0) {
                double pitch = 3150 * (0.52 + 0.48 * Math.exp(-s / 0.42)), tumble = 0.62 + 0.38 * Math.sin(2 * Math.PI * (31 * s - 11 * s * s));
                double ping = 0;
                for (int m = 0; m < 4; m++) { ringPhase[m] += 2 * Math.PI * pitch * ring[m] / SR; ping += Math.sin(ringPhase[m]) * ringAmp[m] * Math.exp(-s * m * 2.2); }
                v += ping * 0.17 * (1 + 0.25 * p) * tumble * Math.exp(-s / (0.20 + 0.10 * p)) * clamp(s / 0.002) * clamp((length - t) / 0.05);
            }
            y[i] = Math.tanh(v * 1.15);
        }
        return y;
    }
/** With suppressor: neither valve crack nor bolt nor hiss, just the pressure as a dull thud with a soft breath of air behind it. */
static double[] push(double p) {
    Random r = new Random(607);
    double breath = 0.075 + 0.11 * p, length = 0.7 + 0.5 * p, thump = 0;
    double[] y = new double[n(length)];
    Filter body = new Filter(), air = new Filter();
    for (int i = 0; i < y.length; i++) {
        double t = i / (double) SR, noise = r.nextGaussian() * 0.33;
        thump += 2 * Math.PI * exp(t / 0.13, 165 - 20 * p, 46) / SR;
        double v = Math.sin(thump) * (0.95 + 0.3 * p) * Math.exp(-t / (0.060 + 0.045 * p)) * clamp(t / 0.003);
        body.run(noise, exp(t / 0.12, 620, 170), 0.7);
        v += body.low * 3.6 * Math.exp(-t / (0.045 + 0.02 * p)) * clamp(t / 0.003);
        air.run(noise, exp(t / (3 * breath), 760 + 120 * p, 260), 0.6);
        v += air.low * (1.5 + 0.5 * p) * Math.exp(-t / breath) * clamp(t / 0.012) * clamp((length - t) / 0.08);
        y[i] = Math.tanh(v * 1.1);
    }
    return lowpass(y, 900 + 100 * p);
}

// ---- equipping ----

/** Stock slides out and locks. Iron's starts equip sounds 0.1 s late, so the click at 0.5 s meets STOCK_OUT = 0.6 s in GenGeraet06Animations. */
static double[] equip() {
    double[] y = new double[n(0.8)];
    Random r = new Random(77);
    Filter scrape = new Filter(), tube = new Filter(), cloth = new Filter(), dull = new Filter();
    double from = 0.26, to = 0.5;
    for (int i = 0; i < y.length; i++) {
        double t = i / (double) SR, noise = r.nextGaussian() * 0.33, v = 0;
        // hands on the gun
        cloth.run(noise, 900, 0.6);
        v += cloth.band * 0.30 * (Math.exp(-Math.pow((t - 0.10) / 0.05, 2)) + 0.6 * Math.exp(-Math.pow((t - 0.68) / 0.05, 2)));
        v += (clack(t - 0.21, 1150, 0.010) * 0.10 + clack(t - 0.21, 2480, 0.006) * 0.06);
        // two rods in their guides: gets faster, brighter and a bit louder, with a fine rattle
        double f = clamp((t - from) / (to - from));
        if (f > 0 && f < 1) {
            scrape.run(noise, lerp(f, 1900, 3300), 2.2); tube.run(noise, lerp(f, 620, 900), 5);
            double rattle = 0.72 + 0.28 * Math.sin(2 * Math.PI * (45 * (t - from) + 90 * (t - from) * (t - from)));
            v += (scrape.band * 0.75 + tube.band * 0.55) * (0.25 + 0.75 * f) * rattle * clamp(f / 0.08) * clamp((1 - f) / 0.03);
        }
        // the catch snaps in: hard, short, and the plate answers dull
        double c = t - to;
        if (c >= 0) {
            dull.run(noise, 1700, 0.7);
            v += dull.low * 1.5 * Math.exp(-c / 0.006) + clack(c, 210, 0.022) * 0.45;
            double[] modes = {980, 1730, 2640, 3890, 5350}, amps = {0.30, 0.26, 0.20, 0.13, 0.07}, taus = {0.022, 0.018, 0.013, 0.009, 0.006};
            for (int m = 0; m < 5; m++) v += (clack(c, modes[m], taus[m]) + 0.45 * clack(c - 0.026, modes[m] * 1.04, taus[m] * 0.8)) * amps[m];
        }
        y[i] = Math.tanh(v * 1.1) * clamp((0.8 - t) / 0.08);
    }
    double peak = 0; for (double v : y) peak = Math.max(peak, Math.abs(v));
    return gain(y, 0.8 / peak);
}
static double clack(double t, double f, double tau) { return t < 0 ? 0 : Math.sin(2 * Math.PI * f * t) * Math.exp(-t / tau); }

    // ---- charging ----

    static final double SUCK = 2.8, SUCK_TAIL = 0.35;

    /** One sample stream of moving air for charge c: rushing, whistling through the slots, fluttering louvres. */
    static class Suction {
        final Random r; final Filter wide = new Filter(), wide2 = new Filter(), whistle = new Filter(), rumble = new Filter(); double phase, flutter;
        Suction(long seed) { r = new Random(seed); }
        double next(double c, double wobble) {
            double noise = r.nextGaussian() * 0.33;
            wide.run(noise, exp(c, 330, 2300) * (1 + 0.05 * wobble), 0.8 + 0.7 * c);
            wide2.run(noise, exp(c, 700, 5200), 0.7);
            rumble.run(noise, exp(c, 110, 210), 0.9);
            double tone = exp(c, 780, 2950) * (1 + 0.012 * wobble);
            whistle.run(noise, tone, 28);
            phase += 2 * Math.PI * tone / SR;
            flutter += 2 * Math.PI * exp(c, 9, 25) / SR;
            double shake = 1 - 0.22 * c * (0.5 + 0.5 * Math.sin(flutter));
            return (wide.band * 1.5 + wide2.band * 0.4 * c + rumble.low * 1.3 * (1 - 0.4 * c) + whistle.band * 0.7 * c + Math.sin(phase) * 0.022 * c * c * (0.75 + 0.25 * wobble)) * shake;
        }
    }
    static double wobble(double t) { return Math.sin(2 * Math.PI * 1.5 * t) * 0.6 + Math.sin(2 * Math.PI * 3.5 * t + 1) * 0.4; }

    static double[] suck() {
        double[] y = new double[n(SUCK + SUCK_TAIL)];
        Suction s = new Suction(11);
        for (int i = 0; i < y.length; i++) {
            // starts 0.2 s after the trigger
            double t = i / (double) SR, c = clamp((t + 0.2) / 3);
            double amp = 0.10 + 0.90 * Math.pow(c, 1.5);
            if (t > SUCK) amp *= Math.pow(1 - (t - SUCK) / SUCK_TAIL, 1.2);
            y[i] = s.next(c, wobble(t)) * amp * clamp(t / 0.06);
        }
        return y;
    }
    /** 2 s at full charge, quieter; the end is blended into the beginning. */
    static double[] hold() {
        int len = n(2), fade = n(0.4);
        double[] raw = new double[len + fade];
        Suction s = new Suction(12);
        for (int i = 0; i < n(0.2); i++) s.next(1, 0);
        for (int i = 0; i < raw.length; i++) raw[i] = s.next(1, wobble(i / (double) SR)) * 0.5;
        double[] y = Arrays.copyOf(raw, len);
        for (int i = 0; i < fade; i++) { double t = i / (double) fade; y[i] = raw[i] * Math.sqrt(t) + raw[len + i] * Math.sqrt(1 - t); }
        return y;
    }
    static double[] release() {
        double[] y = new double[n(0.45)];
        Random r = new Random(13); Filter f = new Filter(), g = new Filter();
        for (int i = 0; i < y.length; i++) {
            double t = i / (double) SR, noise = r.nextGaussian() * 0.33;
            f.run(noise, exp(t / 0.3, 4200, 700), 0.9); g.run(noise, exp(t / 0.25, 900, 220), 0.8);
            y[i] = (f.band * 1.5 + g.low * 0.8) * Math.exp(-t / 0.10) * clamp(t / 0.008) * clamp((0.45 - t) / 0.05);
        }
        return y;
    }

    // ---- space ----

    /** Impulse response of a wide valley: a few echoes, then a dense tail that gets darker. No direct sound. */
    static double[] space(double rt, double cutoff, long seed) {
        double[] h = new double[n(rt * 1.05)];
        Random r = new Random(seed); Filter f = new Filter();
        for (int i = 0; i < h.length; i++) {
            double t = i / (double) SR;
            f.run(r.nextGaussian(), exp(t / rt, cutoff, cutoff * 0.22), 0.6);
            h[i] = f.low * Math.exp(-6.9 * t / rt) * clamp((t - 0.012) / 0.03);
        }
        for (double at : new double[]{0.031, 0.057, 0.094, 0.151, 0.236}) if (at < rt) {
            int o = n(at * (1 + 0.15 * r.nextDouble())); double a = 5 * Math.exp(-3 * at) * (r.nextBoolean() ? 1 : -1);
            for (int i = 0; i < 40 && o + i < h.length; i++) h[o + i] += a * Math.exp(-i / 9.0) / 3;
        }
        double e = 0; for (double v : h) e += v * v;
        for (int i = 0; i < h.length; i++) h[i] /= Math.sqrt(e);
        return h;
    }
    static double[] convolve(double[] x, double[] h, boolean circular) {
        int len = x.length + h.length - 1, size = Integer.highestOneBit(len - 1) * 2;
        double[] a = Arrays.copyOf(x, size), ai = new double[size], b = Arrays.copyOf(h, size), bi = new double[size];
        fft(a, ai, false); fft(b, bi, false);
        for (int i = 0; i < size; i++) { double re = a[i] * b[i] - ai[i] * bi[i]; ai[i] = a[i] * bi[i] + ai[i] * b[i]; a[i] = re; }
        fft(a, ai, true);
        if (!circular) return Arrays.copyOf(a, len);
        double[] y = new double[x.length];
        for (int i = 0; i < len; i++) y[i % y.length] += a[i];
        return y;
    }
    static void fft(double[] re, double[] im, boolean inverse) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = 2 * Math.PI / len * (inverse ? 1 : -1);
            double[] c = new double[len / 2], s = new double[len / 2];
            for (int k = 0; k < len / 2; k++) { c[k] = Math.cos(ang * k); s[k] = Math.sin(ang * k); }
            for (int i = 0; i < n; i += len) for (int k = 0; k < len / 2; k++) {
                int u = i + k, v = u + len / 2; double xr = re[v] * c[k] - im[v] * s[k], xi = re[v] * s[k] + im[v] * c[k];
                re[v] = re[u] - xr; im[v] = im[u] - xi; re[u] += xr; im[u] += xi;
            }
        }
        if (inverse) for (int i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
    }

    // ---- level ----

    static double energy(double[] x) { double e = 0; for (double v : x) e += v * v; return 10 * Math.log10(e / SR + 1e-12); }
    static double[] gain(double[] x, double g) { double[] y = x.clone(); for (int i = 0; i < y.length; i++) y[i] *= g; return y; }
    /** Brings the energy to this level (dB, like the measured recordings of the other guns); peaks bend softly below full scale. */
    static double[] level(double[] x, double target) {
        double[] y = x;
        for (int k = 0; k < 12; k++) {
            y = gain(y, db(Math.min(12, target - energy(y))));
            for (int i = 0; i < y.length; i++) { double a = Math.abs(y[i]); if (a > 0.7) y[i] = Math.signum(y[i]) * (0.7 + 0.25 * Math.tanh((a - 0.7) / 0.25)); }
        }
        return y;
    }
    static double[] mix(double[] a, double ga, double[] b, double gb) {
        double[] y = new double[Math.max(a.length, b.length)];
        for (int i = 0; i < a.length; i++) y[i] += a[i] * ga;
        for (int i = 0; i < b.length; i++) y[i] += b[i] * gb;
        return y;
    }
    static double[] fadeOut(double[] x, double seconds) { int f = n(seconds); for (int i = 0; i < f; i++) x[x.length - 1 - i] *= i / (double) f; return x; }

    static void write(String name, double[] x, boolean asDemo) {
        if (!name.matches(only)) return;
        JOBS.add(POOL.submit(() -> {
            ByteBuffer b = ByteBuffer.allocate(44 + x.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(36 + x.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(x.length * 2);
            for (double v : x) b.putShort((short) Math.round(Math.max(-1, Math.min(1, v)) * 32767));
            Path wav = Files.createTempFile("g06", ".wav");
            Files.write(wav, b.array());
            Path to = (asDemo ? demo : out).resolve(name + ".ogg");
            Files.createDirectories(to.getParent());
            encode(wav, to, "libvorbis", "96k");
            if (asDemo) encode(wav, demo.resolve(name + ".mp3"), "libmp3lame", "160k");
            Files.delete(wav);
            return null;
        }));
    }
    static void encode(Path wav, Path to, String codec, String rate) throws Exception {
        Process p = new ProcessBuilder(ffmpeg, "-y", "-loglevel", "error", "-i", wav.toString(), "-ar", "48000", "-ac", "1", "-c:a", codec, "-b:a", rate, "-map_metadata", "-1", to.toString()).inheritIO().start();
        if (p.waitFor() != 0) throw new IOException("ffmpeg failed for " + to);
    }

    public static void main(String[] a) throws Exception {
        ffmpeg = a[0]; out = Path.of(a[1]); demo = Path.of(a[2]); if (a.length > 3) only = a[3];
        // distance, low pass, share of the direct sound, share of the reverb, energy in dB: normal ones measured on vetterli_71_cyclone, suppressed on vetterli_71_silencer
        double[][] normal = {{-1, 20000, 1, 0.26, -18.0}, {0, 20000, 1, 0.28, -20.0}, {5, 14000, 1, 0.38, -19.5}, {20, 8500, 1, 0.6, -20.6}, {50, 5000, 0.8, 0.85, -22.5},
            {100, 3000, 0.6, 1, -25.2}, {200, 1700, 0.38, 1, -28.0}, {300, 1100, 0.25, 1, -31.0}, {400, 750, 0.16, 1, -35.0}};
        double[][] quiet = {{-1, 20000, 1, 0.16, -21.5}, {0, 20000, 1, 0.18, -23.0}, {5, 6000, 1, 0.25, -24.0}, {20, 3000, 1, 0.45, -28.0}, {50, 1800, 0.7, 0.8, -34.5}, {100, 1100, 0.45, 1, -42.0}};
        double[] near = space(1.5, 5200, 1), far = space(3.4, 3000, 2);
        String[] stages = {"", "_half", "_full"};
        Map<String, double[]> demos = new HashMap<>();
        for (int s = 0; s < 3; s++) for (boolean silenced : new boolean[]{false, true}) {
            double[] dry = silenced ? push(s / 2.0) : shot(s / 2.0);
            // reverb parts as loud as the direct sound, the table decides
            double[] wetNear = convolve(dry, near, false), wetFar = convolve(dry, far, false);
            double e = energy(dry); wetNear = gain(wetNear, db(e - energy(wetNear))); wetFar = gain(wetFar, db(e - energy(wetFar)));
            for (double[] t : silenced ? quiet : normal) {
                double deep = clamp((t[0] - 5) / 95);
                double[] wet = mix(wetNear, Math.sqrt(1 - deep), wetFar, Math.sqrt(deep));
                double[] y = mix(dry, t[2], wet, t[3]);
                if (t[1] < 20000) y = lowpass(y, t[1]);
                y = highpass(y, 28);
                y = Arrays.copyOf(y, Math.min(y.length, n(silenced ? 1.6 + 0.4 * s : t[0] < 50 ? 2.4 + 0.4 * s : 3.6 + 0.4 * s)));
                // near ones can not get much louder without clipping, they get longer instead
                y = fadeOut(level(y, t[4] + 1.0 * s), 0.4);
                String name = "geraet_06" + (silenced ? "_silencer" : "") + stages[s] + "_" + (t[0] < 0 ? "self" : (int) t[0] + "");
                write("gun/" + name, y, false);
                demos.put(name, y);
            }
        }
        write("geraet_06/equip", equip(), false);
        // near and loud: the suction reaches about -13 dB at full charge, clearly below a shot
        double[] suck = suck(), hold = hold(), release = release(), room = space(1.9, 3600, 3);
        double peak = 0; for (double v : suck) peak = Math.max(peak, Math.abs(v));
        double g = 0.8 / peak;
        suck = gain(suck, g); hold = gain(hold, g); release = level(release, -26);
        double[] suckWet = convolve(suck, room, false), holdWet = convolve(hold, room, true), releaseWet = convolve(release, room, false);
        double wet = db(energy(suck) - energy(suckWet)) * 0.95;
        suckWet = gain(suckWet, wet); holdWet = gain(holdWet, wet); releaseWet = gain(releaseWet, wet);
        // the reverb loop takes over where the suction ends, otherwise its tail would be heard twice
        suckWet = Arrays.copyOf(suckWet, n(SUCK + SUCK_TAIL)); int f = n(SUCK_TAIL);
        for (int i = 0; i < f; i++) suckWet[suckWet.length - 1 - i] *= i / (double) f;
        fadeOut(releaseWet, 0.5);
        Object[][] charging = {{"suck", suck}, {"suck_reverb", suckWet}, {"hold", hold}, {"hold_reverb", holdWet}, {"release", release}, {"release_reverb", releaseWet}};
        for (Object[] c : charging) write("geraet_06/" + c[0], (double[]) c[1], false);

        write("shot_normal", demos.get("geraet_06_self"), true);
        write("shot_full_charge", demos.get("geraet_06_full_self"), true);
        write("shot_200_blocks", demos.get("geraet_06_200"), true);
        write("shot_suppressed_v2", demos.get("geraet_06_silencer_self"), true);
        write("shot_suppressed_full_charge_v2", demos.get("geraet_06_silencer_full_self"), true);
        write("shot_suppressed_50_blocks_v2", demos.get("geraet_06_silencer_50"), true);
        write("equip", equip(), true);
        write("suction_near", suctionDemo(suck, hold, suckWet, holdWet, 0), true);
        // small in the file as in the game, here raised by 12 dB to be heard at all
        write("suction_100_blocks_plus12dB", gain(suctionDemo(suck, hold, suckWet, holdWet, 100), db(12)), true);
        for (Future<?> j : JOBS) j.get();
        POOL.shutdown();
        System.out.println("shot energy normal/half/full self: " + energy(demos.get("geraet_06_self")) + " / " + energy(demos.get("geraet_06_half_self")) + " / " + energy(demos.get("geraet_06_full_self")));
    }

    /** 3 s of charging and 2 s held, mixed like client/ChargeSound does it. */
    static double[] suctionDemo(double[] suck, double[] hold, double[] suckWet, double[] holdWet, double distance) {
        double t = clamp((distance - 4) / 124), all = 0.6 * Math.pow(0.1, t), dry = all * (1 - 0.75 * t), wet = all * lerp(Math.sqrt(t), 0.3, 1);
        double[] y = new double[n(5)];
        for (int i = 0; i < y.length; i++) {
            if (i < suck.length) y[i] += suck[i] * dry + suckWet[i] * wet;
            int h = i - n(2.65);
            if (h >= 0) y[i] += (hold[h % hold.length] * dry + holdWet[h % holdWet.length] * wet) * clamp(h / (double) n(0.3));
        }
        return fadeOut(y, 0.3);
    }
}
