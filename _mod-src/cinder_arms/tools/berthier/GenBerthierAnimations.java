import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations (idle, fire, reload, equip) of Berthier, Berthier Chauchat and Chauchat.
 * Usage: java -cp gson.jar tools/berthier/GenBerthierAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * bolt: rotation z +70 = unlocked, position z +4.5 = open (movement of the Vetterli). Keyframe: time x y z [easing]
 *
 * Berthier, one reload animation holds both ways (BerthierReload, BerthierClipAdjuster and StagedReload must match):
 *   0.00-0.80 open the bolt
 *   0.80-1.60 clip with three rounds   empty: 0.00-1.60, then jump to 2.40 = 2.4 s
 *   1.60-2.40 two single rounds        otherwise: 0.00-0.80, then jump to the last n rounds = 1.6 s + 0.4 s per round (like the Vetterli)
 *   2.40-3.20 close the bolt, back to idle
 * All parts start and end in the same pose (VIEW, HAND, bolt open).
 * Berthier Chauchat, 4.0 s: left hand changes the magazine, the rounds count when it clicks in (BC_IN), then the bolt is worked once.
 * Chauchat, 3.6 s: the same with its magazine (CH_IN), then the left hand pulls the charging tube back (CH_PULL) and lets it go.
 */
public class GenBerthierAnimations {
    static final double OPEN = 0.8, CLIP = 0.8, ROUND = 0.4;
    static final int SINGLES = 2;
    static final double BC_IN = 2.2, CH_IN = 2.05, CH_PULL = 2.62;

    static final String VIEW = "-10 -26 0", VIEW_POS = "3 1 4";
    static final String HAND = "-6.5 -3 1", HAND_ROT = "-112 -25 0", LOAD_ROT = "-110 -30 0";
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 0 -16", LEFT_ROT = "-62.4998 17.4999 90.0001";
    static final String KNOB_DOWN = "-2.6 -0.9 -3.2", KNOB_UP = "-3.6 2.9 -3.2", KNOB_BACK = "-3.6 2.9 1.3";
    static final String C_GRIP = "-0.5 -3.6 -0.6", C_LEFT = "0.4 -2.6 -18.4", C_LEFT_ROT = "-75 25 60";

    static JsonObject ANIMS = new JsonObject();

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    /** key at a computed time */
    static String k(double time, String rest) { return t(time) + " " + rest; }
    static String add(String a, String b, int sign) {
        String[] p = a.split(" "), q = b.split(" ");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) s.append(i > 0 ? " " : "").append(t(Double.parseDouble(p[i]) + sign * Double.parseDouble(q[i])));
        return s.toString();
    }
    static String[] keys(String bone, String ch, Object... parts) {
        List<String> l = new ArrayList<>(List.of(bone, ch));
        for (Object o : parts) if (o instanceof String s) l.add(s); else for (Object s : (List<?>) o) l.add((String) s);
        return l.toArray(new String[0]);
    }
    static void anim(String name, double length, boolean loop, String[]... keys) {
        JsonObject a = new JsonObject(), bones = new JsonObject();
        if (loop) a.addProperty("loop", true); else a.addProperty("animation_length", length);
        for (String[] k : keys) {
            if (!bones.has(k[0])) bones.add(k[0], new JsonObject());
            JsonObject ch = new JsonObject();
            if (k.length == 3) ch.add("vector", vec(k[2].split(" "), 0));
            else {
                double last = -1;
                for (int i = 2; i < k.length; i++) {
                    String[] p = k[i].split(" ");
                    if (Double.parseDouble(p[0]) <= last) throw new IllegalStateException(name + " " + k[0] + " " + k[1] + ": time " + p[0]);
                    last = Double.parseDouble(p[0]);
                    JsonObject key = new JsonObject();
                    key.add("vector", vec(p, 1));
                    if (i > 2) key.addProperty("easing", p.length > 4 ? p[4] : "easeInOutSine");
                    ch.add(p[0].contains(".") ? p[0] : p[0] + ".0", key);
                }
            }
            bones.getAsJsonObject(k[0]).add(k[1], ch);
        }
        a.add("bones", bones);
        ANIMS.add(name, a);
    }
    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }
    static void write(String dir, String name) throws Exception {
        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(dir, name + ".animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
        ANIMS = new JsonObject();
    }

    static final String[] LR = {"left_arm", "rotation", LEFT_ROT}, LP = {"left_arm", "position", LEFT};

    /** idle, fire and equip of both bolt action guns: the movements of the Vetterli */
    static void boltAction(boolean moon) {
        List<String[]> idle = new ArrayList<>(List.of(new String[]{"right_arm", "rotation", GRIP_ROT}, new String[]{"right_arm", "position", GRIP}, LR, LP));
        if (moon) { idle.add(new String[]{"magazine", "position", "0 0 0"}); idle.add(new String[]{"magazine", "rotation", "0 0 0"}); }
        anim("idle", 0, true, idle.toArray(new String[0][]));
        // 1.4 s = 28 ticks fire delay: recoil, then the bolt is worked once
        anim("fire", 1.4, false,
            keys("root", "rotation", "0.0 0 0 0", "0.1 -10 1.2 5 easeOutSine", "0.34 0 -2 9", "0.5 -2 -4 13", "0.68 3 -4 12", "0.78 1 -4 12", "0.96 -4 -4 13", "1.08 -1.5 -3 11", "1.34 0 0 0"),
            keys("root", "position", "0.0 0 0 0", "0.1 0 -0.8 5 easeOutSine", "0.34 0.2 -0.4 0", "0.5 0.4 0.2 0", "0.68 0.4 -0.2 1.3", "0.78 0.4 0 0.8", "0.96 0.4 0.1 -0.9", "1.08 0.3 -0.3 -0.2", "1.34 0 0 0"),
            keys("bolt", "rotation", "0.0 0 0 0", "0.44 0 0 0", "0.55 0 0 70 easeOutSine", "0.96 0 0 70", "1.07 0 0 0 easeInSine"),
            keys("bolt", "position", "0.0 0 0 0", "0.55 0 0 0", "0.7 0 0 4.5 easeInSine", "0.79 0 0 4.5", "0.96 0 0 0 easeInSine"),
            keys("right_arm", "position", "0.0 " + GRIP, "0.16 " + GRIP, "0.36 -3.6 -1 -2.6", "0.44 " + KNOB_DOWN, "0.55 " + KNOB_UP + " easeOutSine",
                "0.7 " + KNOB_BACK + " easeInSine", "0.79 " + KNOB_BACK, "0.96 " + KNOB_UP + " easeInSine", "1.07 " + KNOB_DOWN + " easeInSine", "1.16 -3.4 -1.4 -2.4", "1.34 " + GRIP),
            keys("right_arm", "rotation", "0.0 " + GRIP_ROT, "0.16 " + GRIP_ROT, "0.36 -102 -22 0", "0.55 -108 -30 0", "0.7 -106 -28 0", "0.96 -108 -30 0", "1.1 -102 -22 0", "1.34 " + GRIP_ROT),
            LR, LP);
        // raised from the hip into the shoulder, bolt pushed shut on the way
        anim("equip", 0.95, false,
            keys("root", "rotation", "0.0 -55 -12 22", "0.42 -8 -8 16 easeOutSine", "0.6 -10 -7 15", "0.7 -3 -4 9", "0.92 0 0 0"),
            keys("root", "position", "0.0 -2 -13 6", "0.42 0.4 -0.6 0.4 easeOutSine", "0.6 0.4 0 -0.8", "0.7 0.2 -0.5 -0.2", "0.92 0 0 0"),
            keys("bolt", "rotation", "0.0 0 0 70", "0.58 0 0 70", "0.68 0 0 0 easeInSine"),
            keys("bolt", "position", "0.0 0 0 4.5", "0.4 0 0 4.5", "0.58 0 0 0 easeInSine"),
            keys("right_arm", "position", "0.0 " + KNOB_BACK, "0.4 " + KNOB_BACK, "0.58 " + KNOB_UP + " easeInSine", "0.68 " + KNOB_DOWN + " easeInSine", "0.9 " + GRIP),
            keys("right_arm", "rotation", "0.0 -106 -28 0", "0.58 -108 -30 0", "0.68 -102 -22 0", "0.9 " + GRIP_ROT),
            LR, LP);
    }

    static void berthierReload() {
        String top = "-1.4 5.4 -4.6", in = "-1.4 2 -4.6", roundTop = "-1.3 4.4 -4.8", roundIn = "-1.3 2.2 -4.8";
        List<String> pos = new ArrayList<>(), rot = new ArrayList<>(), rr = new ArrayList<>(), rp = new ArrayList<>(), one = new ArrayList<>(), oneRot = new ArrayList<>();
        // the whole clip goes into the magazine, pushed down with the thumb
        double c = OPEN, s = c + CLIP;
        pos.addAll(List.of(k(c + 0.24, "-1.5 7.4 -4.5 easeOutSine"), k(c + 0.33, top + " easeInSine"), k(c + 0.38, top), k(c + 0.55, in + " easeInSine"), k(c + 0.6, in), k(s, HAND)));
        rot.addAll(List.of(k(c + 0.24, LOAD_ROT), k(c + 0.6, LOAD_ROT), k(s, HAND_ROT)));
        rr.addAll(List.of(k(c + 0.38, "-8.5 -26 0.5"), k(c + 0.55, "-5.5 -25 2 easeInSine"), k(c + 0.68, "-11 -26.5 -0.5"), k(s, VIEW)));
        rp.addAll(List.of(k(c + 0.38, "3 0.8 4"), k(c + 0.55, "3 0.2 4 easeInSine"), k(c + 0.68, "3 1.15 4"), k(s, VIEW_POS)));
        String away = add(HAND, top, -1), lift = "0 2.5 0";
        for (int i = 0; i < SINGLES; i++) {
            double b = s + ROUND * i;
            pos.addAll(List.of(k(b + 0.16, roundTop + " easeOutSine"), k(b + 0.26, roundIn + " easeInSine"), k(b + 0.4, HAND)));
            rot.addAll(List.of(k(b + 0.16, LOAD_ROT), k(b + 0.26, LOAD_ROT), k(b + 0.4, HAND_ROT)));
            rr.addAll(List.of(k(b + 0.16, VIEW), k(b + 0.26, "-7.5 -25.5 1"), k(b + 0.4, VIEW)));
            rp.addAll(List.of(k(b + 0.16, VIEW_POS), k(b + 0.26, "3 0.6 4"), k(b + 0.4, VIEW_POS)));
            String far = add(add(HAND, roundTop, -1), lift, 1), low = add(add(roundIn, roundTop, -1), lift, 1);
            one.addAll(List.of(k(b + 0.005, far), k(b + 0.16, lift + " easeOutSine"), k(b + 0.26, low + " easeInSine"), k(b + 0.28, low), k(b + 0.395, far)));
            oneRot.addAll(List.of(k(b + 0.005, "-25 20 0"), k(b + 0.16, "0 0 0"), k(b + 0.28, "0 0 0"), k(b + 0.395, "-25 20 0")));
        }
        double end = s + ROUND * SINGLES;
        pos.addAll(List.of(k(end + 0.2, KNOB_BACK), k(end + 0.33, KNOB_UP + " easeInSine"), k(end + 0.43, KNOB_DOWN + " easeInSine"), k(end + 0.52, "-3.2 -1.4 -2.2"), k(end + 0.7, GRIP)));
        rot.addAll(List.of(k(end + 0.2, "-106 -28 0"), k(end + 0.33, "-108 -30 0"), k(end + 0.43, "-102 -26 0"), k(end + 0.7, GRIP_ROT)));
        rr.addAll(List.of(k(end + 0.2, "-9 -22 4"), k(end + 0.33, "-12 -18 9"), k(end + 0.45, "-6 -12 9"), k(end + 0.7, "1.5 0 0"), k(end + 0.8, "0 0 0")));
        rp.addAll(List.of(k(end + 0.2, "2.4 0.9 3.4"), k(end + 0.33, "1.8 0.9 1.6"), k(end + 0.45, "1.2 0.4 1.4"), k(end + 0.7, "0 -0.25 0.6"), k(end + 0.8, "0 0 0")));
        anim("reload", end + 0.8, false,
            keys("root", "rotation", "0.0 0 0 0", "0.3 -8 -14 8", "0.43 -8 -18 12", "0.57 -4 -22 6", k(OPEN, VIEW), rr),
            keys("root", "position", "0.0 0 0 0", "0.3 1.4 0.6 1.6", "0.43 1.8 0.8 1.8", "0.57 2.4 0.6 3.6", k(OPEN, VIEW_POS), rp),
            keys("bolt", "rotation", "0.0 0 0 0", "0.32 0 0 0", "0.43 0 0 70 easeOutSine", k(end + 0.33, "0 0 70"), k(end + 0.43, "0 0 0 easeInSine")),
            keys("bolt", "position", "0.0 0 0 0", "0.43 0 0 0", "0.56 0 0 4.5 easeInSine", k(end + 0.2, "0 0 4.5"), k(end + 0.33, "0 0 0 easeInSine")),
            // the clip hangs 2.2 above its place in the magazine when the hand is at the top
            keys("clip", "position", "0.0 " + away, k(c, away), k(c + 0.24, add(add("-1.5 7.4 -4.5", top, -1), "0 1 0", 1) + " easeOutSine"), k(c + 0.33, "0 1 0 easeInSine"), k(c + 0.38, "0 1 0"),
                k(c + 0.55, "0 -2.4 0 easeInSine"), k(s, "0 -2.4 0")),
            keys("clip", "rotation", "0.0 -25 20 0", k(c, "-25 20 0"), k(c + 0.24, "-6 0 0"), k(c + 0.33, "0 0 0")),
            keys("cartridge", "position", "0.0 " + add(add(HAND, roundTop, -1), lift, 1), one),
            keys("cartridge", "rotation", "0.0 -25 20 0", oneRot),
            keys("right_arm", "position", "0.0 " + GRIP, "0.14 -2.8 -1.4 -1.4", "0.32 " + KNOB_DOWN, "0.43 " + KNOB_UP + " easeOutSine", "0.56 " + KNOB_BACK + " easeInSine", k(OPEN, HAND), pos),
            keys("right_arm", "rotation", "0.0 " + GRIP_ROT, "0.32 -102 -26 0", "0.43 -108 -30 0", "0.56 -106 -28 0", k(OPEN, HAND_ROT), rot),
            LR, LP);
    }

    /** What the left hand does with the half-moon magazine; hand = where it holds the magazine in the gun. */
    static class Swap {
        final List<String> mag = new ArrayList<>(), magRot = new ArrayList<>(), arm = new ArrayList<>(), armRot = new ArrayList<>();
        final String hold, rot;
        Swap(String hold, String rot) { this.hold = hold; this.rot = rot; mag.add("0.0 0 0 0"); magRot.add("0.0 0 0 0"); }
        /** magazine and hand together */
        void both(double time, String offset, String ease) { mag.add(k(time, offset + ease)); arm.add(k(time, add(hold, offset, 1) + ease)); }
        /** from grabbing at a to clicking in at b: rock out, down out of sight, up with a fresh one */
        void run(double a, double b) {
            both(a, "0 0 0", "");
            both(a + 0.08, "0 0 0", "");
            magRot.add(k(a + 0.08, "0 0 0")); magRot.add(k(a + 0.2, "9 0 0")); // front end first
            both(a + 0.2, "0 -1.2 0.4", " easeInSine");
            both(a + 0.3, "0.4 -3.4 0.4", " easeInSine");
            both(a + 0.52, "5 -20 5", " easeInSine");
            magRot.add(k(a + 0.52, "16 0 22 easeInSine")); magRot.add(k(a + 0.7, "14 0 18"));
            both(a + 0.7, "4.5 -21 4", "");
            both(b - 0.42, "0.8 -5 0.8", " easeOutSine");
            magRot.add(k(b - 0.42, "10 0 3 easeOutSine")); magRot.add(k(b - 0.2, "8 0 0"));
            both(b - 0.2, "0.2 -2.2 0.5", "");
            both(b, "0 0 0", " easeInSine");
            magRot.add(k(b, "0 0 0 easeInSine"));
            arm.add(k(b + 0.1, hold));
            armRot.add(k(a, rot)); armRot.add(k(b + 0.1, rot));
        }
    }

    static void berthierChauchatReload() {
        Swap m = new Swap("1.8 -5.4 -8.4", "-62 35 66");
        m.run(0.4, BC_IN);
        double b = BC_IN, o = 2.72; // o = the hand is at the knob
        String view = "-13 -14 -28", viewPos = "-0.6 2 -1";
        anim("reload", 4, false,
            keys("root", "rotation", "0.0 0 0 0", "0.3 " + view, "0.48 " + view, "0.62 -9 -15 -31", "0.95 -11 -13 -28", k(b - 0.2, "-12 -13 -28"), k(b, "-18 -12 -25 easeInSine"), k(b + 0.12, "-12 -13 -27"),
                k(o, "-4 -5 8"), k(o + 0.13, "-3 -5 13"), k(o + 0.28, "3 -5 12"), k(o + 0.4, "1 -5 12"), k(o + 0.58, "-5 -5 13"), k(o + 0.7, "-1.5 -3 10"), "3.8 1 0 0", "3.95 0 0 0"),
            keys("root", "position", "0.0 0 0 0", "0.3 " + viewPos, "0.48 " + viewPos, "0.62 -0.6 1.5 -1", k(b - 0.2, "-0.6 1.8 -1"), k(b, "-0.6 2.8 -1 easeInSine"), k(b + 0.12, viewPos),
                k(o, "0.4 0.2 0"), k(o + 0.28, "0.4 -0.2 1.3"), k(o + 0.4, "0.4 0 0.8"), k(o + 0.58, "0.4 0.1 -0.9"), k(o + 0.7, "0.3 -0.3 -0.2"), "3.8 0 -0.1 0.2", "3.95 0 0 0"),
            keys("magazine", "position", m.mag), keys("magazine", "rotation", m.magRot),
            keys("left_arm", "position", "0.0 " + LEFT, "0.22 2.6 -3 -12", m.arm, k(b + 0.32, "2.4 -2.6 -13"), k(b + 0.5, LEFT)),
            keys("left_arm", "rotation", "0.0 " + LEFT_ROT, m.armRot, k(b + 0.5, LEFT_ROT)),
            keys("bolt", "rotation", "0.0 0 0 0", k(o, "0 0 0"), k(o + 0.12, "0 0 70 easeOutSine"), k(o + 0.56, "0 0 70"), k(o + 0.67, "0 0 0 easeInSine")),
            keys("bolt", "position", "0.0 0 0 0", k(o + 0.12, "0 0 0"), k(o + 0.28, "0 0 4.5 easeInSine"), k(o + 0.38, "0 0 4.5"), k(o + 0.56, "0 0 0 easeInSine")),
            keys("right_arm", "position", "0.0 " + GRIP, k(b + 0.12, GRIP), k(o - 0.12, "-3.6 -1 -2.6"), k(o, KNOB_DOWN), k(o + 0.12, KNOB_UP + " easeOutSine"), k(o + 0.28, KNOB_BACK + " easeInSine"),
                k(o + 0.38, KNOB_BACK), k(o + 0.56, KNOB_UP + " easeInSine"), k(o + 0.67, KNOB_DOWN + " easeInSine"), k(o + 0.77, "-3.4 -1.4 -2.4"), "3.75 " + GRIP),
            keys("right_arm", "rotation", "0.0 " + GRIP_ROT, k(b + 0.12, GRIP_ROT), k(o - 0.12, "-102 -22 0"), k(o + 0.12, "-108 -30 0"), k(o + 0.28, "-106 -28 0"), k(o + 0.56, "-108 -30 0"),
                k(o + 0.7, "-102 -22 0"), "3.75 " + GRIP_ROT));
    }

    static void chauchat() {
        String[] rr = {"right_arm", "rotation", GRIP_ROT}, rp = {"right_arm", "position", C_GRIP}, lr = {"left_arm", "rotation", C_LEFT_ROT}, lp = {"left_arm", "position", C_LEFT};
        // everything the other animations move has its rest pose here, otherwise GeckoLib would let it glide back
        anim("idle", 0, true, new String[]{"charging_handle", "position", "0 0 0"}, new String[]{"magazine", "position", "0 0 0"}, new String[]{"magazine", "rotation", "0 0 0"}, rr, rp, lr, lp);
        // 240 rounds per minute: the next shot restarts this after 0.25 s. Heavy long recoil, the tube runs back and forth with the bolt.
        anim("fire", 0.45, false,
            keys("root", "rotation", "0.0 0 0 0", "0.05 -4.2 0.8 1.6 easeOutSine", "0.17 0.8 -0.3 -0.4", "0.26 -0.4 0 0", "0.42 0 0 0"),
            keys("root", "position", "0.0 0 0 0", "0.05 0 0.1 3.2 easeOutSine", "0.17 0 -0.1 -0.3", "0.26 0 0 0.2", "0.42 0 0 0"),
            keys("charging_handle", "position", "0.0 0 0 0", "0.08 0 0 4 easeOutSine", "0.12 0 0 4", "0.2 0 0 0 easeInSine"),
            rr, rp, lr, lp);
        Swap m = new Swap("1.8 -5 -10.6", "-62 35 66");
        m.run(0.4, CH_IN);
        double b = CH_IN, p = CH_PULL;
        String view = "-13 -14 -28", viewPos = "-0.6 2 -1", tube = "3 2.2 -1.2", tubeBack = "3 2.2 2.8";
        anim("reload", 3.6, false,
            keys("root", "rotation", "0.0 0 0 0", "0.3 " + view, "0.48 " + view, "0.62 -9 -15 -31", "0.95 -11 -13 -28", k(b - 0.2, "-12 -13 -28"), k(b, "-18 -12 -25 easeInSine"), k(b + 0.12, "-12 -14 -28"),
                k(p, "-12 -14 -30"), k(p + 0.2, "-7 -17 -33 easeInSine"), k(p + 0.3, "-8 -16 -32"), k(p + 0.36, "-14 -12 -27 easeOutSine"), "3.35 1.5 0.5 1", "3.55 0 0 0"),
            keys("root", "position", "0.0 0 0 0", "0.3 " + viewPos, "0.48 " + viewPos, "0.62 -0.6 1.5 -1", k(b - 0.2, "-0.6 1.8 -1"), k(b, "-0.6 2.8 -1 easeInSine"), k(b + 0.12, viewPos),
                k(p, viewPos), k(p + 0.2, "-0.6 1.7 0.8 easeInSine"), k(p + 0.3, "-0.6 1.7 0.6"), k(p + 0.36, "-0.6 1.8 -1.6 easeOutSine"), "3.35 0 -0.2 0.3", "3.55 0 0 0"),
            keys("magazine", "position", m.mag), keys("magazine", "rotation", m.magRot),
            // pulled back by hand, then let go: jumps forward
            keys("charging_handle", "position", "0.0 0 0 0", k(p, "0 0 0"), k(p + 0.2, "0 0 4 easeInSine"), k(p + 0.3, "0 0 4"), k(p + 0.35, "0 0 0 linear")),
            keys("left_arm", "position", "0.0 " + C_LEFT, "0.22 2.6 -4.5 -14", m.arm, k(b + 0.3, "4 -1.6 -5"), k(p, tube), k(p + 0.2, tubeBack + " easeInSine"), k(p + 0.3, tubeBack), k(p + 0.42, "4.4 1.6 2.2"), k(p + 0.6, "3 -2.2 -12"), "3.42 " + C_LEFT),
            keys("left_arm", "rotation", "0.0 " + C_LEFT_ROT, m.armRot, k(p, "-50 30 78"), k(p + 0.42, "-50 30 78"), "3.42 " + C_LEFT_ROT),
            rr, rp);
        // raised from the hip
        anim("equip", 0.85, false,
            keys("root", "rotation", "0.0 -55 -12 22", "0.5 -6 -3 5 easeOutSine", "0.68 1.5 0 0", "0.82 0 0 0"),
            keys("root", "position", "0.0 -2 -13 6", "0.5 0.2 0.5 0.6 easeOutSine", "0.68 0 -0.3 -0.2", "0.82 0 0 0"),
            new String[]{"charging_handle", "position", "0 0 0"}, rr, rp, lr, lp);
    }

    public static void main(String[] a) throws Exception {
        boltAction(false); berthierReload(); write(a[0], "berthier");
        boltAction(true); berthierChauchatReload(); write(a[0], "berthier_chauchat");
        chauchat(); write(a[0], "chauchat");
    }
}
