import com.google.gson.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes all animations of the Mosin-Nagant (idle, fire with bolt cycling, reload, equip).
 * Usage: java -cp gson.jar GenMosinAnimations.java src/main/resources/assets/cinder_arms/animations/item/mosin_nagant.animation.json
 *
 * right_arm.position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle),
 * right_arm.rotation turns the forearm, which points away from the finger tips.
 * bolt: rotation z +70 = unlocked, position z +4 = fully open. clip / cartridge follow the hand.
 * Keyframe: time x y z [easing]
 *
 * One reload animation holds both ways of loading, every reload jumps over the part it does not need
 * (CinderGuns.MOSIN_NAGANT, MosinReload and MosinClipAdjuster must match):
 *   0.00-0.70 open the bolt
 *   0.70-1.70 stripper clip           empty rifle: 0.00-1.70, then jump to 3.70 = 2.5 s
 *   1.70-3.70 four single rounds      otherwise: 0.00-0.70, then jump to the last n rounds = 1.5 s + 0.5 s per round
 *   3.70-4.50 close the bolt, back to idle
 * All parts start and end in the same pose (VIEW, HAND, bolt open).
 */
public class GenMosinAnimations {
    static final double OPEN = 0.7, SINGLE = 1.7, ROUND = 0.5;
    static final int ROUNDS = 4;
    static final String VIEW = "-10 -26 0", VIEW_POS = "3 1 4";
    static final String HAND = "-6.5 -3 1", HAND_ROT = "-112 -25 0", LOAD_ROT = "-110 -30 0";
    static final double CLIP_PUSH = -3.1;
    static final String CLIP_TOP = "-1.4 5.2 -4.4", CLIP_IN = "-1.4 2.5 -4.4", CLIP_OUT = "-0.9 3.9 -4.6";
    static final String ROUND_TOP = "-1.3 4.2 -4.6", ROUND_IN = "-1.3 2.2 -4.6";
    static final String KNOB_DOWN = "-2.7 -0.9 -2.7", KNOB_UP = "-3.6 2.9 -2.7", KNOB_BACK = "-3.6 2.9 1.3";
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

    public static void main(String[] a) throws Exception {
        anim("idle", 0, true,
            new String[]{"right_arm", "rotation", GRIP_ROT}, new String[]{"right_arm", "position", GRIP},
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        // 1.6 s = 32 ticks fire delay: recoil, then the bolt is worked once
        anim("fire", 1.6, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.1 -11 1.3 5 easeOutSine", "0.38 0 -2 9", "0.56 -2 -4 13", "0.76 3 -4 12", "0.88 1 -4 12",
                "1.09 -4 -4 13", "1.23 -1.5 -3 11", "1.53 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.1 0 -0.8 5.5 easeOutSine", "0.38 0.2 -0.4 0", "0.56 0.4 0.2 0", "0.76 0.4 -0.2 1.3", "0.88 0.4 0 0.8",
                "1.09 0.4 0.1 -0.9", "1.23 0.3 -0.3 -0.2", "1.53 0 0 0"},
            new String[]{"bolt", "rotation", "0.0 0 0 0", "0.5 0 0 0", "0.62 0 0 70 easeOutSine", "1.09 0 0 70", "1.21 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.62 0 0 0", "0.79 0 0 4 easeInSine", "0.9 0 0 4", "1.09 0 0 0 easeInSine"},
            new String[]{"right_arm", "position", "0.0 " + GRIP, "0.18 " + GRIP, "0.4 -3.6 -1 -2.1", "0.5 " + KNOB_DOWN, "0.62 " + KNOB_UP + " easeOutSine",
                "0.79 " + KNOB_BACK + " easeInSine", "0.9 " + KNOB_BACK, "1.09 " + KNOB_UP + " easeInSine", "1.21 " + KNOB_DOWN + " easeInSine", "1.31 -3.4 -1.4 -1.9", "1.53 " + GRIP},
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.18 " + GRIP_ROT, "0.4 -102 -22 0", "0.62 -108 -30 0", "0.79 -106 -28 0", "1.09 -108 -30 0",
                "1.24 -102 -22 0", "1.53 " + GRIP_ROT},
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        List<String> pos = new ArrayList<>(), rot = new ArrayList<>(), rr = new ArrayList<>(), rp = new ArrayList<>(), one = new ArrayList<>(), oneRot = new ArrayList<>();
        // the clip: one push for all five rounds, the empty clip leaves with the hand
        double c = OPEN;
        pos.add(t(c + 0.28) + " -1.5 7.4 -4.3 easeOutSine"); pos.add(t(c + 0.38) + " " + CLIP_TOP + " easeInSine"); pos.add(t(c + 0.45) + " " + CLIP_TOP);
        pos.add(t(c + 0.64) + " " + CLIP_IN + " easeInSine"); pos.add(t(c + 0.7) + " " + CLIP_IN); pos.add(t(c + 0.8) + " -2.4 6 -3.4 easeOutSine"); pos.add(t(c + 1.0) + " " + HAND + " easeInSine");
        rot.add(t(c + 0.28) + " " + LOAD_ROT); rot.add(t(c + 0.8) + " " + LOAD_ROT); rot.add(t(c + 1.0) + " " + HAND_ROT);
        rr.add(t(c + 0.36) + " " + VIEW); rr.add(t(c + 0.45) + " -8.5 -26 0.5"); rr.add(t(c + 0.64) + " -5.5 -25 2 easeInSine"); rr.add(t(c + 0.8) + " -11 -26.5 -0.5"); rr.add(t(c + 1.0) + " " + VIEW);
        rp.add(t(c + 0.36) + " " + VIEW_POS); rp.add(t(c + 0.45) + " 3 0.8 4"); rp.add(t(c + 0.64) + " 3 0.2 4 easeInSine"); rp.add(t(c + 0.8) + " 3 1.15 4"); rp.add(t(c + 1.0) + " " + VIEW_POS);
        // single rounds
        for (int i = 0; i < ROUNDS; i++) {
            double s = SINGLE + ROUND * i;
            pos.add(t(s + 0.2) + " " + ROUND_TOP + " easeOutSine"); pos.add(t(s + 0.32) + " " + ROUND_IN + " easeInSine"); pos.add(t(s + 0.5) + " " + HAND);
            rot.add(t(s + 0.2) + " " + LOAD_ROT); rot.add(t(s + 0.32) + " " + LOAD_ROT); rot.add(t(s + 0.5) + " " + HAND_ROT);
            rr.add(t(s + 0.2) + " " + VIEW); rr.add(t(s + 0.32) + " -7.5 -25.5 1"); rr.add(t(s + 0.5) + " " + VIEW);
            rp.add(t(s + 0.2) + " " + VIEW_POS); rp.add(t(s + 0.32) + " 3 0.6 4"); rp.add(t(s + 0.5) + " " + VIEW_POS);
            one.add(t(s) + " " + diff(HAND, ROUND_TOP, 1.5)); one.add(t(s + 0.2) + " 0 1.5 0 easeOutSine"); one.add(t(s + 0.32) + " " + diff(ROUND_IN, ROUND_TOP, 1.5) + " easeInSine");
            one.add(t(s + 0.34) + " " + diff(ROUND_IN, ROUND_TOP, 1.5)); one.add(t(s + 0.5) + " " + diff(HAND, ROUND_TOP, 1.5));
            oneRot.add(t(s) + " -25 20 0"); oneRot.add(t(s + 0.2) + " 0 0 0"); oneRot.add(t(s + 0.34) + " 0 0 0"); oneRot.add(t(s + 0.5) + " -25 20 0");
        }
        double end = SINGLE + ROUND * ROUNDS;
        pos.add(t(end + 0.2) + " " + KNOB_BACK); pos.add(t(end + 0.33) + " " + KNOB_UP + " easeInSine"); pos.add(t(end + 0.43) + " " + KNOB_DOWN + " easeInSine");
        pos.add(t(end + 0.52) + " -3.2 -1.4 -1.7"); pos.add(t(end + 0.7) + " " + GRIP);
        rot.add(t(end + 0.2) + " -106 -28 0"); rot.add(t(end + 0.33) + " -108 -30 0"); rot.add(t(end + 0.43) + " -102 -26 0"); rot.add(t(end + 0.7) + " " + GRIP_ROT);
        rr.add(t(end + 0.2) + " -9 -22 4"); rr.add(t(end + 0.33) + " -12 -18 9"); rr.add(t(end + 0.45) + " -6 -12 9"); rr.add(t(end + 0.7) + " 1.5 0 0"); rr.add(t(end + 0.8) + " 0 0 0");
        rp.add(t(end + 0.2) + " 2.4 0.9 3.4"); rp.add(t(end + 0.33) + " 1.8 0.9 1.6"); rp.add(t(end + 0.45) + " 1.2 0.4 1.4"); rp.add(t(end + 0.7) + " 0 -0.25 0.6"); rp.add(t(end + 0.8) + " 0 0 0");
        String away = diff(HAND, CLIP_TOP, 0);
        anim("reload", end + 0.8, false,
            cat(new String[]{"root", "rotation", "0.0 0 0 0", "0.28 -8 -14 8", "0.4 -8 -18 12", "0.55 -4 -22 6", t(OPEN) + " " + VIEW}, rr),
            cat(new String[]{"root", "position", "0.0 0 0 0", "0.28 1.4 0.6 1.6", "0.4 1.8 0.8 1.8", "0.55 2.4 0.6 3.6", t(OPEN) + " " + VIEW_POS}, rp),
            new String[]{"bolt", "rotation", "0.0 0 0 0", "0.3 0 0 0", "0.41 0 0 70 easeOutSine", t(end + 0.33) + " 0 0 70", t(end + 0.43) + " 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.41 0 0 0", "0.54 0 0 4 easeInSine", t(end + 0.2) + " 0 0 4", t(end + 0.33) + " 0 0 0 easeInSine"},
            new String[]{"clip", "position", "0.0 " + away, t(c) + " " + away, t(c + 0.28) + " " + diff("-1.5 7.4 -4.3", CLIP_TOP, 0) + " easeOutSine", t(c + 0.38) + " 0 0 0 easeInSine",
                t(c + 0.7) + " 0 0 0", t(c + 0.8) + " " + diff("-2.4 6 -3.4", CLIP_OUT, 0) + " easeOutSine", t(c + 1.0) + " " + diff(HAND, CLIP_OUT, 0) + " easeInSine"},
            new String[]{"clip", "rotation", "0.0 -25 20 0", t(c) + " -25 20 0", t(c + 0.28) + " -6 0 0", t(c + 0.38) + " 0 0 0", t(c + 0.7) + " 0 0 0", t(c + 0.8) + " 12 0 -10", t(c + 1.0) + " 20 20 -20"},
            new String[]{"clip_rounds", "position", "0.0 0 0 0", t(c + 0.45) + " 0 0 0", t(c + 0.64) + " 0 " + CLIP_PUSH + " 0 easeInSine"},
            cat(new String[]{"cartridge", "position", "0.0 " + diff(HAND, ROUND_TOP, 1.5)}, one),
            cat(new String[]{"cartridge", "rotation", "0.0 -25 20 0"}, oneRot),
            cat(new String[]{"right_arm", "position", "0.0 " + GRIP, "0.14 -2.8 -1.4 -0.9", "0.3 " + KNOB_DOWN, "0.41 " + KNOB_UP + " easeOutSine", "0.54 " + KNOB_BACK + " easeInSine",
                t(OPEN) + " " + HAND}, pos),
            cat(new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.3 -102 -26 0", "0.41 -108 -30 0", "0.54 -106 -28 0", t(OPEN) + " " + HAND_ROT}, rot),
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        // raised from the hip into the shoulder, bolt pushed shut on the way
        anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -8 -8 16 easeOutSine", "0.6 -10 -7 15", "0.7 -3 -4 9", "0.92 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.4 -0.6 0.4 easeOutSine", "0.6 0.4 0 -0.8", "0.7 0.2 -0.5 -0.2", "0.92 0 0 0"},
            new String[]{"bolt", "rotation", "0.0 0 0 70", "0.58 0 0 70", "0.68 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 4", "0.4 0 0 4", "0.58 0 0 0 easeInSine"},
            new String[]{"right_arm", "position", "0.0 " + KNOB_BACK, "0.4 " + KNOB_BACK, "0.58 " + KNOB_UP + " easeInSine", "0.68 " + KNOB_DOWN + " easeInSine", "0.9 " + GRIP},
            new String[]{"right_arm", "rotation", "0.0 -106 -28 0", "0.58 -108 -30 0", "0.68 -102 -22 0", "0.9 " + GRIP_ROT},
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
