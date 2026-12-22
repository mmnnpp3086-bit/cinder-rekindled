import com.google.gson.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes all animations of the Avtomat (idle, fire, reload_1 to reload_15, equip).
 * Usage: java -cp gson.jar GenAvtomatAnimations.java src/main/resources/assets/cinder_arms/animations/item/avtomat.animation.json
 *
 * Same conventions as tools/mosin_nagant/GenMosinAnimations.java, but the bolt does not turn: position z +4 = fully open.
 * Keyframe: time x y z [easing]
 *
 * One reload animation per number of rounds: a stripper clip for every five, the rest one by one
 * (AvtomatReload has the same times and plays "reload_n"):
 *   0.70 s pull the bolt open, it stays open; 1.00 s per clip; 0.50 s per single round; 0.80 s push the bolt shut, back to idle
 * All parts start and end in the same pose (VIEW, HAND, bolt open).
 */
public class GenAvtomatAnimations {
    static final double OPEN = 0.7, CLIP = 1.0, ROUND = 0.5;
    static final int MAGAZINE = 15;
    static final String VIEW = "-10 -26 0", VIEW_POS = "3 1 4";
    static final String HAND = "-6.5 -3 1", HAND_ROT = "-112 -25 0", LOAD_ROT = "-110 -30 0";
    static final double CLIP_PUSH = -3.1;
    static final String CLIP_TOP = "-1.4 5.2 -4.4", CLIP_IN = "-1.4 2.5 -4.4", CLIP_OUT = "-0.9 3.9 -4.6";
    static final String ROUND_TOP = "-1.3 4.2 -4.6", ROUND_IN = "-1.3 2.2 -4.6";
    /** Fingers on the knob of the bolt handle, bolt closed / open. */
    static final String PULL = "-3.7 1.3 -2", PULLED = "-3.7 1.3 2", PULL_ROT = "-106 -28 0";
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 0 -16", LEFT_ROT = "-62.4998 17.4999 90.0001";

    static final JsonObject ANIMS = new JsonObject();

    /** a - b as "x y z", y raised by up */
    static String diff(String a, String b, double up) {
        String[] p = a.split(" "), q = b.split(" ");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) s.append(i > 0 ? " " : "").append(t(Double.parseDouble(p[i]) - Double.parseDouble(q[i]) + (i == 1 ? up : 0)));
        return s.toString();
    }

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    static void anim(String name, double length, boolean loop, String[]... keys) {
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
        ANIMS.add(name, a);
    }
    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }
    static String[] cat(String[] a, java.util.List<String> b) {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.List.of(a)); l.addAll(b); return l.toArray(new String[0]);
    }

    static String[] k(String... s) { return s; }
    static final String[] LEFT_R = k("left_arm", "rotation", LEFT_ROT), LEFT_P = k("left_arm", "position", LEFT);

    public static void main(String[] a) throws Exception {
        anim("idle", 0, true, k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP), LEFT_R, LEFT_P);

        // One shot of the burst. The next one restarts this animation after 0.1 s, so everything is back at rest by then;
        // only the last shot gets to show the settling after it.
        anim("fire", 0.5, false,
            k("root", "rotation", "0.0 0 0 0", "0.04 -5 0.8 2.5 easeOutSine", "0.1 0 0 0", "0.2 2 -0.6 -1.2", "0.33 -0.8 0.2 0.4", "0.48 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.04 0 -0.3 3.2 easeOutSine", "0.1 0 0 0", "0.2 0 0.1 -0.5", "0.33 0 0 0.15", "0.48 0 0 0"),
            k("bolt", "position", "0.0 0 0 0", "0.05 0 0 4 easeOutSine", "0.1 0 0 0 easeInSine"),
            k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP), LEFT_R, LEFT_P);

        for (int n = 1; n <= MAGAZINE; n++) reload("reload_" + n, n / 5, n % 5);
        // Iron's default name, same as the full magazine
        reload("reload", 3, 0);

        // raised from the hip into the shoulder, bolt pushed shut on the way
        anim("equip", 0.95, false,
            k("root", "rotation", "0.0 -55 -12 22", "0.42 -8 -8 16 easeOutSine", "0.6 -10 -7 15", "0.7 -3 -4 9", "0.92 0 0 0"),
            k("root", "position", "0.0 -2 -13 6", "0.42 0.4 -0.6 0.4 easeOutSine", "0.6 0.4 0 -0.8", "0.7 0.2 -0.5 -0.2", "0.92 0 0 0"),
            k("bolt", "position", "0.0 0 0 4", "0.4 0 0 4", "0.58 0 0 0 easeInSine"),
            k("right_arm", "position", "0.0 " + PULLED, "0.4 " + PULLED, "0.58 " + PULL + " easeInSine", "0.64 " + PULL, "0.9 " + GRIP),
            k("right_arm", "rotation", "0.0 " + PULL_ROT, "0.64 " + PULL_ROT, "0.9 " + GRIP_ROT), LEFT_R, LEFT_P);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }

    static List<String> keys(String... s) { return new ArrayList<>(List.of(s)); }
    static void add(List<String> l, double t, String v) { l.add(t(t) + " " + v); }

    static void reload(String name, int clips, int rounds) {
        String away = diff(HAND, CLIP_TOP, 0), oneAway = diff(HAND, ROUND_TOP, 1.5), oneIn = diff(ROUND_IN, ROUND_TOP, 1.5);
        // gun turned to the left, bolt pulled open
        List<String> rr = keys("root", "rotation", "0.0 0 0 0", "0.3 -8 -14 8", "0.4 -8 -18 11", "0.55 -4 -22 6", t(OPEN) + " " + VIEW);
        List<String> rp = keys("root", "position", "0.0 0 0 0", "0.3 1.4 0.6 1.6", "0.4 1.8 0.8 1.6", "0.55 2.4 0.6 3.8", t(OPEN) + " " + VIEW_POS);
        List<String> pos = keys("right_arm", "position", "0.0 " + GRIP, "0.14 -3.4 -0.8 -1.2", "0.32 " + PULL, "0.38 " + PULL, "0.54 " + PULLED + " easeInSine", t(OPEN) + " " + HAND);
        List<String> rot = keys("right_arm", "rotation", "0.0 " + GRIP_ROT, "0.32 " + PULL_ROT, "0.54 " + PULL_ROT, t(OPEN) + " " + HAND_ROT);
        List<String> clip = keys("clip", "position", "0.0 " + away), clipRot = keys("clip", "rotation", "0.0 -25 20 0"), pushed = keys("clip_rounds", "position", "0.0 0 0 0");
        List<String> one = keys("cartridge", "position", "0.0 " + oneAway), oneRot = keys("cartridge", "rotation", "0.0 -25 20 0");

        // a clip: one push for all five rounds, the empty clip leaves with the hand; it is invisible when it jumps back for the next one
        for (int i = 0; i < clips; i++) {
            double c = OPEN + CLIP * i;
            add(pos, c + 0.28, "-1.5 7.4 -4.3 easeOutSine"); add(pos, c + 0.38, CLIP_TOP + " easeInSine"); add(pos, c + 0.45, CLIP_TOP);
            add(pos, c + 0.64, CLIP_IN + " easeInSine"); add(pos, c + 0.7, CLIP_IN); add(pos, c + 0.8, "-2.4 6 -3.4 easeOutSine"); add(pos, c + 1.0, HAND + " easeInSine");
            add(rot, c + 0.28, LOAD_ROT); add(rot, c + 0.8, LOAD_ROT); add(rot, c + 1.0, HAND_ROT);
            add(rr, c + 0.36, VIEW); add(rr, c + 0.45, "-8.5 -26 0.5"); add(rr, c + 0.64, "-5.5 -25 2 easeInSine"); add(rr, c + 0.8, "-11 -26.5 -0.5"); add(rr, c + 1.0, VIEW);
            add(rp, c + 0.36, VIEW_POS); add(rp, c + 0.45, "3 0.8 4"); add(rp, c + 0.64, "3 0.2 4 easeInSine"); add(rp, c + 0.8, "3 1.15 4"); add(rp, c + 1.0, VIEW_POS);
            add(clip, c + 0.01, away); add(clip, c + 0.28, diff("-1.5 7.4 -4.3", CLIP_TOP, 0) + " easeOutSine"); add(clip, c + 0.38, "0 0 0 easeInSine"); add(clip, c + 0.7, "0 0 0");
            add(clip, c + 0.8, diff("-2.4 6 -3.4", CLIP_OUT, 0) + " easeOutSine"); add(clip, c + 0.99, diff(HAND, CLIP_OUT, 0) + " easeInSine");
            add(clipRot, c + 0.01, "-25 20 0"); add(clipRot, c + 0.28, "-6 0 0"); add(clipRot, c + 0.38, "0 0 0"); add(clipRot, c + 0.7, "0 0 0"); add(clipRot, c + 0.8, "12 0 -10"); add(clipRot, c + 0.99, "20 20 -20");
            add(pushed, c + 0.01, "0 0 0"); add(pushed, c + 0.45, "0 0 0"); add(pushed, c + 0.64, "0 " + CLIP_PUSH + " 0 easeInSine"); add(pushed, c + 0.99, "0 " + CLIP_PUSH + " 0");
        }
        // single rounds
        for (int i = 0; i < rounds; i++) {
            double s = OPEN + CLIP * clips + ROUND * i;
            add(pos, s + 0.2, ROUND_TOP + " easeOutSine"); add(pos, s + 0.32, ROUND_IN + " easeInSine"); add(pos, s + 0.5, HAND);
            add(rot, s + 0.2, LOAD_ROT); add(rot, s + 0.32, LOAD_ROT); add(rot, s + 0.5, HAND_ROT);
            add(rr, s + 0.2, VIEW); add(rr, s + 0.32, "-7.5 -25.5 1"); add(rr, s + 0.5, VIEW);
            add(rp, s + 0.2, VIEW_POS); add(rp, s + 0.32, "3 0.6 4"); add(rp, s + 0.5, VIEW_POS);
            add(one, s, oneAway); add(one, s + 0.2, "0 1.5 0 easeOutSine"); add(one, s + 0.32, oneIn + " easeInSine"); add(one, s + 0.34, oneIn); add(one, s + 0.49, oneAway);
            add(oneRot, s, "-25 20 0"); add(oneRot, s + 0.2, "0 0 0"); add(oneRot, s + 0.34, "0 0 0"); add(oneRot, s + 0.49, "-25 20 0");
        }
        // bolt shut, back to idle
        double end = OPEN + CLIP * clips + ROUND * rounds;
        add(pos, end + 0.2, PULLED); add(pos, end + 0.33, PULL + " easeInSine"); add(pos, end + 0.4, PULL); add(pos, end + 0.52, "-3.4 -0.8 -1.2"); add(pos, end + 0.7, GRIP);
        add(rot, end + 0.2, PULL_ROT); add(rot, end + 0.4, PULL_ROT); add(rot, end + 0.7, GRIP_ROT);
        add(rr, end + 0.2, "-9 -22 4"); add(rr, end + 0.33, "-12 -18 9"); add(rr, end + 0.45, "-6 -12 8"); add(rr, end + 0.7, "1.5 0 0"); add(rr, end + 0.8, "0 0 0");
        add(rp, end + 0.2, "2.4 0.9 3.4"); add(rp, end + 0.33, "1.8 0.9 1.4"); add(rp, end + 0.45, "1.2 0.4 1.4"); add(rp, end + 0.7, "0 -0.25 0.6"); add(rp, end + 0.8, "0 0 0");

        List<String[]> all = new ArrayList<>();
        for (List<String> l : List.of(rr, rp, pos, rot, clip, clipRot, pushed, one, oneRot)) all.add(l.toArray(new String[0]));
        all.add(k("bolt", "position", "0.0 0 0 0", "0.38 0 0 0", "0.54 0 0 4 easeInSine", t(end + 0.2) + " 0 0 4", t(end + 0.33) + " 0 0 0 easeInSine"));
        all.add(LEFT_R); all.add(LEFT_P);
        anim(name, end + 0.8, false, all.toArray(new String[0][]));
    }
}
