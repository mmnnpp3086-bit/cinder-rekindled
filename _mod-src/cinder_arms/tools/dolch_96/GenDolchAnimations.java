import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Dolch 96 (idle, fire, reload, equip).
 * Usage: java -cp gson.jar tools/dolch_96/GenDolchAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * Arm position = finger tips in model units (x + = left, z negative = muzzle), forearm points along the bone's +y. One handed gun: the left arm
 * waits below the screen and only comes up for the reload. bolt: z +STROKE = open. hammer: 0 = cocked, positive = fallen, negative = pushed down by the bolt.
 * Keyframe: time x y z [easing]
 *
 * One reload animation holds both ways of loading, every reload jumps over the part it does not need (DolchReload and DolchClipAdjuster must match):
 *   0.00-0.70 left hand pulls the bolt open
 *   0.70-2.00 stripper clip, ten rounds     empty gun: 0.00-2.00, then jump to 5.60 = 2.6 s
 *   2.00-5.60 nine single rounds            otherwise: 0.00-0.70, then jump to the last n rounds = 1.3 s + 0.4 s per round
 *   5.60-6.20 the bolt jumps shut, back to idle
 * All parts start and end in the same pose (VIEW, HAND, bolt open).
 */
public class GenDolchAnimations {
    static final double OPEN = 0.7, SINGLE = 2.0, ROUND = 0.4, STROKE = 3.0;
    static final int ROUNDS = 9;
    /** the gun sits this much lower than drawn, see GenDolch (HAND has it included) */
    static final double DROP = 1.6;
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0", AWAY = "12 -8 6", AWAY_ROT = "-107.5 0 0";
    static final String VIEW = "-8 -30 -20", VIEW_POS = "8 0 0";
    /** left hand fetching rounds, at the ears of the bolt, on the clip, on a single round */
    static final String HAND = "9 -7.6 1", HAND_ROT = "-150 -30 -30", LOAD_ROT = "-168 -24 -52", EARS_ROT = "-130 -28 -10";
    static final double[] EARS = {1.2, 5.6 - DROP, 3};
    /** finger tips while the clip sits in the receiver, travel of the rounds */
    static final double[] ON_CLIP = {0.9, 11.7 - DROP, -2.7}, ON_ROUND = {0.9, 8.1 - DROP, -3};
    static final double PUSH = 4.75, ROUND_PUSH = 1.3;

    static final JsonObject ANIMS = new JsonObject();
    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    static String p(double[] v, double x, double y, double z) { return t(v[0] + x) + " " + t(v[1] + y) + " " + t(v[2] + z); }
    /** position of a held part when the hand is at pos, seen from the grip point */
    static String held(String pos, double[] grip) { String[] q = pos.split(" "); return t(Double.parseDouble(q[0]) - grip[0]) + " " + t(Double.parseDouble(q[1]) - grip[1]) + " " + t(Double.parseDouble(q[2]) - grip[2]); }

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
                    double at = Double.parseDouble(p[0]);
                    if (at <= last) throw new IllegalStateException(name + " " + k[0] + ": keys out of order at " + p[0]);
                    last = at;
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
    static String[] k(String bone, String ch, List<String> keys) { List<String> l = new ArrayList<>(List.of(bone, ch)); l.addAll(keys); return l.toArray(new String[0]); }
    static List<String> list(String... s) { return new ArrayList<>(List.of(s)); }
    /** VIEW with small additions */
    static String add(String base, double x, double y, double z) { String[] q = base.split(" "); return t(Double.parseDouble(q[0]) + x) + " " + t(Double.parseDouble(q[1]) + y) + " " + t(Double.parseDouble(q[2]) + z); }

    public static void main(String[] a) throws Exception {
        String[] rightRot = {"right_arm", "rotation", GRIP_ROT}, rightPos = {"right_arm", "position", GRIP};
        String[] leftRot = {"left_arm", "rotation", AWAY_ROT}, leftPos = {"left_arm", "position", AWAY};
        String open = "0 0 " + t(STROKE);
        // everything the other animations move has its rest pose here, so a cancelled reload ends with the bolt shut
        anim("idle", 0, true, new String[]{"bolt", "position", "0 0 0"}, new String[]{"hammer", "rotation", "0 0 0"}, new String[]{"trigger", "rotation", "0 0 0"}, rightRot, rightPos, leftRot, leftPos);

        // 0.4 s between shots: hammer falls, the bolt flies back over it and cocks it again
        anim("fire", 0.4, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.06 -15 1 2 easeOutSine", "0.17 -7 0.5 1", "0.3 0.8 0 0", "0.39 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.05 0 0.5 2.7 easeOutSine", "0.18 0 0.1 0.9", "0.3 0 -0.15 -0.1", "0.39 0 0 0"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.045 " + open + " easeOutSine", "0.075 " + open, "0.14 0 0 0 easeInSine"},
            new String[]{"hammer", "rotation", "0.0 42 0 0", "0.035 -24 0 0 linear", "0.1 -24 0 0", "0.14 0 0 0"},
            new String[]{"trigger", "rotation", "0.0 -16 0 0", "0.12 -16 0 0", "0.24 0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        String ears = p(EARS, 0, 0, 0), earsBack = p(EARS, 0, 0, STROKE);
        String viewEars = add(VIEW, 2, -4, 2), posEars = add(VIEW_POS, 0, 0, 0);
        List<String> rr = list("0.0 0 0 0", "0.1 -4 0 0", "0.34 " + viewEars, "0.4 " + viewEars, "0.53 " + add(viewEars, -3, 0, 0) + " easeInSine", t(OPEN) + " " + VIEW);
        List<String> rp = list("0.0 0 0 0", "0.1 0 0.4 0", "0.34 " + posEars, "0.4 " + posEars, "0.53 " + add(posEars, 0, -0.2, 0.7) + " easeInSine", t(OPEN) + " " + VIEW_POS);
        List<String> pos = list("0.0 " + AWAY, "0.22 " + p(EARS, 4, -2, 4) + " easeOutSine", "0.36 " + ears, "0.4 " + ears, "0.53 " + earsBack + " easeInSine", "0.56 " + earsBack, t(OPEN) + " " + HAND);
        List<String> rot = list("0.0 " + AWAY_ROT, "0.22 " + EARS_ROT, "0.56 " + EARS_ROT, t(OPEN) + " " + HAND_ROT);

        // ---- the clip: set into the receiver, one long push with the thumb, the empty strip leaves with the hand ----
        double c = OPEN;
        String seat = p(ON_CLIP, 0, 0, 0), above = p(ON_CLIP, 0.6, 2.4, 0.2), down = p(ON_CLIP, 0, -PUSH + 0.6, 0), out = p(ON_CLIP, 2.6, 2.2, 0.8);
        pos.add(t(c + 0.3) + " " + above + " easeOutSine"); pos.add(t(c + 0.42) + " " + seat + " easeInSine"); pos.add(t(c + 0.54) + " " + seat);
        pos.add(t(c + 0.8) + " " + down + " easeInSine"); pos.add(t(c + 0.86) + " " + down); pos.add(t(c + 1.0) + " " + seat); pos.add(t(c + 1.12) + " " + out + " easeOutSine"); pos.add(t(c + 1.3) + " " + HAND + " easeInSine");
        rot.add(t(c + 0.3) + " " + LOAD_ROT); rot.add(t(c + 1.12) + " " + LOAD_ROT); rot.add(t(c + 1.3) + " " + HAND_ROT);
        rr.add(t(c + 0.38) + " " + VIEW); rr.add(t(c + 0.44) + " " + add(VIEW, 1.5, 0, 0)); rr.add(t(c + 0.54) + " " + VIEW); rr.add(t(c + 0.8) + " " + add(VIEW, 5, 0, 1.5) + " easeInSine"); rr.add(t(c + 1.0) + " " + VIEW); rr.add(t(c + 1.12) + " " + add(VIEW, -2, 0, -1)); rr.add(t(c + 1.3) + " " + VIEW);
        rp.add(t(c + 0.38) + " " + VIEW_POS); rp.add(t(c + 0.44) + " " + add(VIEW_POS, 0, -0.2, 0)); rp.add(t(c + 0.54) + " " + VIEW_POS); rp.add(t(c + 0.8) + " " + add(VIEW_POS, 0, -0.8, 0) + " easeInSine"); rp.add(t(c + 1.0) + " " + VIEW_POS); rp.add(t(c + 1.12) + " " + add(VIEW_POS, 0, 0.2, 0)); rp.add(t(c + 1.3) + " " + VIEW_POS);
        String away = held(HAND, ON_CLIP);
        List<String> clip = list("0.0 " + away, t(c) + " " + away, t(c + 0.3) + " " + held(above, ON_CLIP) + " easeOutSine", t(c + 0.42) + " 0 0 0 easeInSine", t(c + 1.0) + " 0 0 0", t(c + 1.12) + " " + held(out, ON_CLIP) + " easeOutSine", t(c + 1.3) + " " + away + " easeInSine");
        List<String> clipRot = list("0.0 -20 0 -40", t(c) + " -20 0 -40", t(c + 0.3) + " 0 0 -6 easeOutSine", t(c + 0.42) + " 0 0 0", t(c + 1.0) + " 0 0 0", t(c + 1.12) + " 6 0 -14", t(c + 1.3) + " -20 0 -50");
        List<String> rounds = list("0.0 0 0 0", t(c + 0.54) + " 0 0 0", t(c + 0.8) + " 0 " + t(-PUSH) + " 0 easeInSine");

        // ---- single rounds, laid into the opening and pressed down ----
        List<String> one = list("0.0 " + held(HAND, ON_ROUND)), oneRot = list("0.0 -30 30 0");
        for (int i = 0; i < ROUNDS; i++) {
            double s = SINGLE + ROUND * i;
            String over = p(ON_ROUND, 0.3, 1.3, 0.1), in = p(ON_ROUND, 0, -ROUND_PUSH, 0);
            pos.add(t(s + 0.17) + " " + over + " easeOutSine"); pos.add(t(s + 0.26) + " " + in + " easeInSine"); pos.add(t(s + ROUND) + " " + HAND);
            rot.add(t(s + 0.17) + " " + LOAD_ROT); rot.add(t(s + 0.26) + " " + LOAD_ROT); rot.add(t(s + ROUND) + " " + HAND_ROT);
            rr.add(t(s + 0.17) + " " + VIEW); rr.add(t(s + 0.27) + " " + add(VIEW, 2, 0, 0.8)); rr.add(t(s + ROUND) + " " + VIEW);
            rp.add(t(s + 0.17) + " " + VIEW_POS); rp.add(t(s + 0.27) + " " + add(VIEW_POS, 0, -0.35, 0)); rp.add(t(s + ROUND) + " " + VIEW_POS);
            one.add(t(s) + " " + held(HAND, ON_ROUND)); one.add(t(s + 0.17) + " " + held(over, ON_ROUND) + " easeOutSine"); one.add(t(s + 0.26) + " " + held(in, ON_ROUND) + " easeInSine"); one.add(t(s + 0.28) + " " + held(in, ON_ROUND)); one.add(t(s + ROUND - 0.01) + " " + held(HAND, ON_ROUND));
            oneRot.add(t(s) + " -30 30 0"); oneRot.add(t(s + 0.17) + " 0 0 0 easeOutSine"); oneRot.add(t(s + 0.28) + " 0 0 0"); oneRot.add(t(s + ROUND - 0.01) + " -30 30 0");
        }

        // ---- the bolt jumps forward on its own, back into the aim ----
        double e = SINGLE + ROUND * ROUNDS;
        pos.add(t(e + 0.32) + " " + AWAY); rot.add(t(e + 0.32) + " " + AWAY_ROT);
        rr.add(t(e + 0.08) + " " + add(VIEW, -2, 0, 0)); rr.add(t(e + 0.17) + " " + add(VIEW, 5, 0, 2) + " easeOutSine"); rr.add(t(e + 0.45) + " -1.5 -0.5 -1"); rr.add(t(e + 0.58) + " 0 0 0");
        rp.add(t(e + 0.08) + " " + VIEW_POS); rp.add(t(e + 0.17) + " " + add(VIEW_POS, 0, -0.3, -0.7) + " easeOutSine"); rp.add(t(e + 0.45) + " 0 -0.2 0.2"); rp.add(t(e + 0.58) + " 0 0 0");
        anim("reload", e + 0.6, false, k("root", "rotation", rr), k("root", "position", rp),
            new String[]{"bolt", "position", "0.0 0 0 0", "0.4 0 0 0", "0.53 " + open + " easeInSine", t(e + 0.09) + " " + open, t(e + 0.14) + " 0 0 0 easeInQuad"},
            new String[]{"hammer", "rotation", "0.0 0 0 0", "0.42 0 0 0", "0.5 -24 0 0", t(e + 0.09) + " -24 0 0", t(e + 0.14) + " 0 0 0"},
            k("clip", "position", clip), k("clip", "rotation", clipRot), k("clip_rounds", "position", rounds), k("cartridge", "position", one), k("cartridge", "rotation", oneRot),
            k("left_arm", "position", pos), k("left_arm", "rotation", rot), rightRot, rightPos);

        // drawn from the hip, the thumb cocks the hammer on the way up
        anim("equip", 0.6, false,
            new String[]{"root", "rotation", "0.0 -42 -26 34", "0.34 4 3 -4 easeOutSine", "0.46 -2.5 0 1", "0.6 0 0 0"},
            new String[]{"root", "position", "0.0 5 -13 4", "0.34 -0.3 0.3 -0.3 easeOutSine", "0.6 0 0 0"},
            new String[]{"hammer", "rotation", "0.0 42 0 0", "0.26 42 0 0", "0.36 -8 0 0", "0.42 0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]).resolve("dolch_96.animation.json"), new GsonBuilder().create().toJson(root) + "\n");
    }
}
