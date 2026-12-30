import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations (idle, fire, reload, equip) of the Uppercut and the Chaincut. Based on tools/conversion/GenConversionAnimations.java.
 * Usage: java -cp gson.jar GenUppercutAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * Conventions: arm position = finger tips in model units (x + = left), forearm points along the bone's +y.
 * One handed gun: the left arm waits below the screen and only comes up for the reload.
 *
 * Reload timeline (CinderGuns.UPPERCUT / CHAINCUT must match: TopLoadConfig, reload cues):
 *   0.00-0.70 half cock, turn the gun on its left side, loading port up;
 *   from 0.70 one cartridge per loop (1.30 s), the cylinder or chain moves on by one chamber each time;
 *   every loop first pushes the old case out with the ejector rod, then the hand fetches and inserts a cartridge;
 *   then 0.50 s: gun back up, hammer cocked.
 *   Every loop starts and ends in the same pose, so Iron's can skip cartridges that are not needed.
 *   A cylinder that has turned by one chamber looks the same as before, so it jumps back unseen after every step.
 */
public class GenUppercutAnimations {
    static final double LOOP_START = 0.7, END = 0.5;
    static final int LINKS = 17;
    static final double R = 2, PITCH = 1.16, TOP = 4.5, STRAND = (LINKS*PITCH - 2*Math.PI*R)/2;
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    static final String AWAY = "12 -8 6", AWAY_ROT = "-107.5 0 0";
    static final int COCKED = -45, HALF = -22;
    /** Gun during the whole reload: right side up, muzzle to the left and away, both ends of the chamber in view. */
    static final String EJECT = "-24 52 88", EJECT_POS = "6.5 3.6 -0.6";
    /** Left hand on the front end of the rod (x and y follow the port), way to it, travel of the rod. */
    static final String AT_ROD = "0 0 -13.3", ROD_ROT = "-175.4 5.9 -200.6", ROD_FAR = "-9.6 13 -5";
    /** Left hand behind the port: fetching a cartridge, moving away from the turning cylinder. */
    static final String HAND = "3 9 11", CLEAR = "-3.5 9 3", GATE_ROT = "-157 13 -158";
    /** Cartridge is in, inside a loop (LongCartridgeAdjuster.PUSHED_IN). */
    static final double IN = 0.94;
    static final double TRAVEL = 5;

    static JsonObject anims;

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }
    /** keys: bone, channel, then either one constant "x y z" or keyframes "time x y z [easing]" */
    static void anim(String name, double length, boolean loop, List<String[]> keys) {
        JsonObject a = new JsonObject(), bones = new JsonObject();
        if (loop) a.addProperty("loop", true); else a.addProperty("animation_length", length);
        for (String[] k : keys) {
            if (!bones.has(k[0])) bones.add(k[0], new JsonObject());
            JsonObject ch = new JsonObject();
            if (k.length == 3) ch.add("vector", vec(k[2].split(" "), 0));
            else for (int i = 2; i < k.length; i++) {
                String[] p = k[i].split(" ");
                JsonObject key = new JsonObject();
                key.add("vector", vec(p, 1));
                if (i > 2) key.addProperty("easing", p.length > 4 ? p[4] : "easeInOutSine");
                ch.add(p[0].contains(".") ? p[0] : p[0] + ".0", key);
            }
            bones.getAsJsonObject(k[0]).add(k[1], ch);
        }
        a.add("bones", bones);
        anims.add(name, a);
    }
    static String[] k(String... s) { return s; }
    static String[] k(String bone, String ch, List<String> keys) {
        List<String> l = new ArrayList<>(List.of(bone, ch)); l.addAll(keys); return l.toArray(new String[0]);
    }

    /** chain path, same as in GenUppercut */
    static double[] link(double i) {
        double s = ((i % LINKS + LINKS) % LINKS)*PITCH, q = Math.PI*R/2, a;
        if (s <= q) { a = s/R; return new double[]{R*Math.sin(a), TOP-R+R*Math.cos(a), Math.toDegrees(a)}; }
        s -= q;
        if (s <= STRAND) return new double[]{R, TOP-R-s, 90};
        s -= STRAND;
        if (s <= 2*q) { a = Math.PI/2 + s/R; return new double[]{R*Math.sin(a), TOP-R-STRAND+R*Math.cos(a), Math.toDegrees(a)}; }
        s -= 2*q;
        if (s <= STRAND) return new double[]{-R, TOP-R-STRAND+s, 270};
        s -= STRAND;
        a = 1.5*Math.PI + s/R; return new double[]{R*Math.sin(a), TOP-R+R*Math.cos(a), Math.toDegrees(a)};
    }

    /** moves the cylinder (and the chain) on by one chamber in each of the given {start, end} spans */
    static void advance(List<String[]> l, boolean chain, List<double[]> spans) {
        // core of the chain gun: a sixth of a turn looks the same as the real chain pitch
        l.add(k("cylinder_spin", "rotation", steps(spans, "0 0 -60", "0 0 0")));
        if (!chain) return;
        for (int i = 0; i < LINKS; i++) {
            double[] a = link(i - 1), m = link(i - 0.5), b = link(i);
            l.add(k("link" + i, "position", steps(spans, t(a[0]-b[0]) + " " + t(a[1]-b[1]) + " 0", "0 0 0")));
            double turn = ((a[2]-b[2]) % 360 - 360) % 360; // -360..0
            if (turn <= -359.99) turn = 0;
            if (turn != 0) l.add(k("link" + i, "rotation", steps(spans, "0 0 " + t(turn), "0 0 0")));
        }
    }
    static List<String> steps(List<double[]> spans, String from, String to) {
        List<String> r = new ArrayList<>();
        if (spans.get(0)[0] > 0) r.add("0.0 " + to);
        for (double[] s : spans) {
            if (s[0] > 0) r.add(t(s[0] - 0.004) + " " + to + " linear");
            r.add(t(s[0]) + " " + from + " linear");
            r.add(t(s[1]) + " " + to);
        }
        return r;
    }

    static String off(String[] a, String[] b) {
        String r = "";
        for (int i = 0; i < 3; i++) r += (i > 0 ? " " : "") + t(Double.parseDouble(a[i]) - Double.parseDouble(b[i]));
        return r;
    }

    static void gun(Path dir, String name, boolean chain, int rounds, double round) throws Exception {
        anims = new JsonObject();
        anim("idle", 0, true, List.of(k("hammer", "rotation", COCKED + " 0 0"), k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP),
            k("left_arm", "rotation", AWAY_ROT), k("left_arm", "position", AWAY)));

        // 0.6 s fire delay: hammer falls, muzzle climbs, the thumb cocks the hammer and the next chamber moves up
        String kick = chain ? "-21" : "-26";
        List<String[]> fire = new ArrayList<>(List.of(
            k("gun", "rotation", "0.0 0 0 0", "0.07 " + (chain ? "-28" : "-34") + " 0 0 easeOutSine", "0.42 0 0 0"),
            k("root", "rotation", "0.0 0 0 0", "0.07 " + kick + " 0 0 easeOutSine", "0.3 -3 2 -11", "0.42 -2 1 -8", "0.62 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.07 0 1.2 4.9 easeOutSine", "0.32 0 -0.6 0.6", "0.48 0 -0.8 0", "0.62 0 0 0"),
            k("hammer", "rotation", "0.0 0 0 0", "0.24 0 0 0", "0.44 " + (COCKED - 5) + " 0 0", "0.5 " + COCKED + " 0 0"),
            k("right_arm", "rotation", "0.0 " + GRIP_ROT, "0.28 -99 -4 -20", "0.5 " + GRIP_ROT),
            k("right_arm", "position", "0.0 " + GRIP, "0.32 -1.2 1.2 0", "0.55 " + GRIP),
            k("left_arm", "rotation", AWAY_ROT), k("left_arm", "position", AWAY)));
        advance(fire, chain, List.of(new double[]{0, 0.44}));
        // the chamber that was fired stays in line with the barrel until the hammer is pulled
        List<String[]> held = new ArrayList<>();
        for (String[] key : fire) {
            if (key[0].equals("cylinder_spin") || key[0].startsWith("link")) held.add(k(key[0], key[1], List.of(key[2], "0.24 " + key[2].substring(key[2].indexOf(' ') + 1).replace(" linear", ""), key[3])));
            else held.add(key);
        }
        anim("fire", 0.65, false, held);

        double e = LOOP_START + round*rounds;
        List<String> pos = new ArrayList<>(List.of("0.0 " + AWAY, "0.3 " + AWAY, t(LOOP_START) + " " + AT_ROD + " easeOutSine"));
        List<String> rot = new ArrayList<>(List.of("0.0 " + AWAY_ROT, "0.3 " + AWAY_ROT, t(LOOP_START) + " " + ROD_ROT + " easeOutSine"));
        pos.add(2, "0.44 " + ROD_FAR); rot.add(2, "0.44 " + ROD_ROT);
        List<String> rr = new ArrayList<>(List.of("0.0 0 0 0", "0.12 -6 0 0", "0.45 " + EJECT, t(LOOP_START) + " " + EJECT));
        List<String> rp = new ArrayList<>(List.of("0.0 0 0 0", "0.12 0 0.5 0", "0.45 " + EJECT_POS, t(LOOP_START) + " " + EJECT_POS));
        List<String> rod = new ArrayList<>(List.of("0.0 0 0 0"));
        List<double[]> spans = new ArrayList<>();
        String[] ar = AT_ROD.split(" "), ep = EJECT_POS.split(" "), ev = EJECT.split(" ");
        // everything happens at the chamber next to the barrel on the right side of the gun, which lies open on top all the time
        double[] port = chain ? link(-1) : new double[]{-0.7, 3.76};
        String rodRest = t(port[0] - 1) + " " + t(port[1] + 0.14) + " " + ar[2], rodBack = t(port[0] - 1) + " " + t(port[1] + 0.14) + " " + t(Double.parseDouble(ar[2]) + TRAVEL);
        String atGate = t(port[0] + 0.1) + " " + t(port[1]) + " 5.2", pushed = t(port[0] + 0.1) + " " + t(port[1]) + " 1.6";
        String ejPos = ep[0] + " " + ep[1] + " " + t(Double.parseDouble(ep[2]) + 0.4);
        String push = t(Double.parseDouble(ev[0]) + 1.6) + " " + ev[1] + " " + t(Double.parseDouble(ev[2]) + 1), pushPos = ep[0] + " " + ep[1] + " " + t(Double.parseDouble(ep[2]) - 0.35);
        pos.set(3, t(LOOP_START) + " " + rodRest + " easeOutSine");
        String side = off(HAND.split(" "), pushed.split(" ")), gate = off(atGate.split(" "), pushed.split(" "));
        List<String> cart = new ArrayList<>(List.of("0.0 " + side));
        for (int i = 0; i < rounds; i++) {
            double s = LOOP_START + round*i;
            // rod pushes the case out and goes forward again, both with the hand on it
            for (List<String> l : List.of(pos, rod)) {
                String rest = l == pos ? rodRest : "0 0 0", back = l == pos ? rodBack : "0 0 " + t(TRAVEL);
                l.add(t(s + 0.04) + " " + rest); l.add(t(s + 0.22) + " " + back); l.add(t(s + 0.27) + " " + back); l.add(t(s + 0.42) + " " + rest);
            }
            rr.add(t(s + 0.04) + " " + EJECT); rp.add(t(s + 0.04) + " " + EJECT_POS); rp.add(t(s + 0.22) + " " + ejPos); rp.add(t(s + 0.42) + " " + EJECT_POS);
            // same chamber from behind: fetch a cartridge, bring it to the open gate, push it in
            rot.add(t(s + 0.42) + " " + ROD_ROT); rot.add(t(s + 0.62) + " " + GATE_ROT); rot.add(t(s + IN + 0.05) + " " + GATE_ROT);
            pos.add(t(s + 0.62) + " " + HAND); pos.add(t(s + 0.78) + " " + atGate); pos.add(t(s + IN) + " " + pushed + " easeInSine");
            cart.add(t(s + 0.62) + " " + side); cart.add(t(s + 0.78) + " " + gate); cart.add(t(s + IN) + " 0 0 0 easeInSine"); cart.add(t(s + 1.0) + " 0 0 0"); cart.add(t(s + 1.05) + " " + side);
            rr.add(t(s + 0.78) + " " + EJECT); rr.add(t(s + IN + 0.01) + " " + push); rr.add(t(s + IN + 0.13) + " " + EJECT);
            rp.add(t(s + 0.78) + " " + EJECT_POS); rp.add(t(s + IN + 0.01) + " " + pushPos); rp.add(t(s + IN + 0.13) + " " + EJECT_POS);
            // hand off, cylinder or chain turns on by one chamber
            pos.add(t(s + IN + 0.09) + " " + CLEAR);
            boolean last = i == rounds - 1; // the last round is always played, Iron's skips the first ones
            pos.add(t(s + round) + " " + (last ? HAND : rodRest)); rot.add(t(s + round) + " " + (last ? GATE_ROT : ROD_ROT));
            rr.add(t(s + round) + " " + EJECT); rp.add(t(s + round) + " " + EJECT_POS);
            spans.add(new double[]{s + IN + 0.06, s + round - 0.02});
        }
        pos.add(t(e + 0.3) + " " + AWAY + " easeInSine"); rot.add(t(e + 0.3) + " " + AWAY_ROT);
        rr.add(t(e + 0.08) + " " + EJECT); rr.add(t(e + 0.32) + " -7 -2 3"); rr.add(t(e + END) + " 0 0 0");
        rp.add(t(e + 0.08) + " " + EJECT_POS); rp.add(t(e + 0.32) + " 0 0.7 0.4"); rp.add(t(e + END) + " 0 0 0");
        List<String[]> reload = new ArrayList<>(List.of(
            k("root", "rotation", rr), k("root", "position", rp), k("left_arm", "position", pos), k("left_arm", "rotation", rot),
            k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP),
            k("hammer", "rotation", "0.0 " + COCKED + " 0 0", "0.08 " + COCKED + " 0 0", "0.22 " + HALF + " 0 0", t(e + 0.26) + " " + HALF + " 0 0", t(e + 0.38) + " " + COCKED + " 0 0")));
        reload.add(k("cartridge", "position", cart));
        reload.add(k("gate", "rotation", "0.0 0 0 0", "0.42 0 0 0", "0.58 0 0 -100", t(e + 0.06) + " 0 0 -100", t(e + 0.2) + " 0 0 0"));
        reload.add(k("ejector", "position", rod));
        advance(reload, chain, spans);
        anim("reload", e + END, false, reload);

        // drawn from the hip, hammer cocked on the way up
        anim("equip", 0.7, false, List.of(
            k("root", "rotation", "0.0 -38 -30 40", "0.38 4 3 -5 easeOutSine", "0.52 -3 0 1", "0.7 0 0 0"),
            k("root", "position", "0.0 5 -13 4", "0.38 -0.3 0.3 -0.3 easeOutSine", "0.7 0 0 0"),
            k("hammer", "rotation", "0.0 0 0 0", "0.34 0 0 0", "0.46 " + COCKED + " 0 0"),
            k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP), k("left_arm", "rotation", AWAY_ROT), k("left_arm", "position", AWAY)));

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", anims);
        Files.writeString(dir.resolve(name + ".animation.json"), new GsonBuilder().create().toJson(root) + "\n");
    }

    public static void main(String[] a) throws Exception {
        gun(Path.of(a[0]), "uppercut", false, 6, 1.3);
        gun(Path.of(a[0]), "chaincut", true, 17, 1.3);
    }
}
