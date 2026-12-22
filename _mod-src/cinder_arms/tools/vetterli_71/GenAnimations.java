import com.google.gson.*;
import java.nio.file.*;

/**
 * Writes all animations of the Vetterli (idle, fire with bolt cycling, reload, equip).
 * Usage: java -cp gson.jar GenAnimations.java src/main/resources/assets/cinder_arms/animations/item/vetterli_71.animation.json
 *
 * right_arm.position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle),
 * right_arm.rotation turns the forearm, which points away from the finger tips.
 * bolt: rotation z +70 = unlocked, position z +4.5 = fully open. gate: position x +0.3 = pushed in.
 * Keyframe: time x y z [easing]
 *
 * Reload timeline (CinderGuns.VETTERLI_71 must match: TopLoadConfig, reload cues):
 *   0.00-0.56 turn the gun and open the bolt, it stays open; rounds through the gate, 0.4 s each, from 0.80 (last one starts at 3.20);
 *   3.60-4.03 push the bolt forward and lock it, 4.40 back to idle.
 *   Every loop starts and ends in the same pose (HAND, bolt open), so Iron's can skip rounds that are not needed.
 */
public class GenAnimations {
    static final double LOOP_START = 0.8, ROUND = 0.4;
    static final int ROUNDS = 7;
    static final String HAND = "-5.2 -2.4 -5.6", HAND_ROT = "-100 -30 0";
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 0 -16", LEFT_ROT = "-62.4998 17.4999 90.0001";

    static final JsonObject ANIMS = new JsonObject();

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

        // 1.4 s = 28 ticks fire delay: recoil, then the bolt is worked once
        anim("fire", 1.4, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.1 -10 1.2 5 easeOutSine", "0.34 0 -2 9", "0.5 -2 -4 13", "0.68 3 -4 12", "0.78 1 -4 12",
                "0.96 -4 -4 13", "1.08 -1.5 -3 11", "1.34 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.1 0 -0.8 5 easeOutSine", "0.34 0.2 -0.4 0", "0.5 0.4 0.2 0", "0.68 0.4 -0.2 1.3", "0.78 0.4 0 0.8",
                "0.96 0.4 0.1 -0.9", "1.08 0.3 -0.3 -0.2", "1.34 0 0 0"},
            new String[]{"bolt", "rotation", "0.0 0 0 0", "0.44 0 0 0", "0.55 0 0 70 easeOutSine", "0.96 0 0 70", "1.07 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.55 0 0 0", "0.7 0 0 4.5 easeInSine", "0.79 0 0 4.5", "0.96 0 0 0 easeInSine"},
            new String[]{"right_arm", "position", "0.0 " + GRIP, "0.16 " + GRIP, "0.36 -3.6 -1 -2.6", "0.44 -2.7 -0.9 -3.2", "0.55 -3.6 2.9 -3.2 easeOutSine",
                "0.7 -3.6 2.9 1.3 easeInSine", "0.79 -3.6 2.9 1.3", "0.96 -3.6 2.9 -3.2 easeInSine", "1.07 -2.7 -0.9 -3.2 easeInSine", "1.16 -3.4 -1.4 -2.4", "1.34 " + GRIP},
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.16 " + GRIP_ROT, "0.36 -102 -22 0", "0.55 -108 -30 0", "0.7 -106 -28 0", "0.96 -108 -30 0",
                "1.1 -102 -22 0", "1.34 " + GRIP_ROT},
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        java.util.List<String> pos = new java.util.ArrayList<>(), rot = new java.util.ArrayList<>(), gate = new java.util.ArrayList<>(),
            rr = new java.util.ArrayList<>(), rp = new java.util.ArrayList<>();
        for (int i = 0; i < ROUNDS; i++) {
            double s = LOOP_START + ROUND * i;
            pos.add(t(s + 0.17) + " -2.6 0.4 -7.4"); pos.add(t(s + 0.25) + " -1.9 0.5 -7.9 easeInSine"); pos.add(t(s + 0.4) + " " + HAND);
            rot.add(t(s + 0.17) + " -100 -42 0"); rot.add(t(s + 0.25) + " -100 -46 0"); rot.add(t(s + 0.4) + " " + HAND_ROT);
            gate.add(t(s + 0.18) + " 0 0 0"); gate.add(t(s + 0.24) + " 0.3 0 0"); gate.add(t(s + 0.3) + " 0.3 0 0"); gate.add(t(s + 0.34) + " 0 0 0");
            rr.add(t(s + 0.17) + " -12 22 40"); rr.add(t(s + 0.26) + " -11 19.5 42"); rr.add(t(s + 0.4) + " -12 22 40");
            rp.add(t(s + 0.17) + " 0.5 2.2 -1"); rp.add(t(s + 0.26) + " 0.85 2.1 -1.2"); rp.add(t(s + 0.4) + " 0.5 2.2 -1");
        }
        double end = LOOP_START + ROUND * ROUNDS; // 3.6
        pos.add(t(end + 0.2) + " -3.6 2.9 1.3"); pos.add(t(end + 0.33) + " -3.6 2.9 -3.2 easeInSine"); pos.add(t(end + 0.43) + " -2.7 -0.9 -3.2 easeInSine");
        pos.add(t(end + 0.52) + " -3.2 -1.4 -2.2"); pos.add(t(end + 0.7) + " " + GRIP);
        rot.add(t(end + 0.2) + " -106 -28 0"); rot.add(t(end + 0.33) + " -108 -30 0"); rot.add(t(end + 0.43) + " -102 -26 0"); rot.add(t(end + 0.7) + " " + GRIP_ROT);
        rr.add(t(end + 0.2) + " -12 22 40"); rr.add(t(end + 0.33) + " -15 22 41"); rr.add(t(end + 0.45) + " -9 20 35"); rr.add(t(end + 0.7) + " 1.5 0 0"); rr.add(t(end + 0.8) + " 0 0 0");
        rp.add(t(end + 0.2) + " 0.5 2.2 -1"); rp.add(t(end + 0.33) + " 0.5 2.3 -1.8"); rp.add(t(end + 0.45) + " 0.5 1.7 -0.9"); rp.add(t(end + 0.7) + " 0 -0.25 0.6"); rp.add(t(end + 0.8) + " 0 0 0");
        anim("reload", end + 0.8, false,
            cat(new String[]{"root", "rotation", "0.0 0 0 0", "0.3 -12 22 38", "0.43 -11 21 44", "0.57 -7 22 41", "0.8 -12 22 40"}, rr),
            cat(new String[]{"root", "position", "0.0 0 0 0", "0.3 0.5 2.2 -1", "0.43 0.5 2.3 -1", "0.57 0.5 2 -0.1", "0.8 0.5 2.2 -1"}, rp),
            new String[]{"bolt", "rotation", "0.0 0 0 0", "0.32 0 0 0", "0.43 0 0 70 easeOutSine", t(end + 0.33) + " 0 0 70", t(end + 0.43) + " 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.43 0 0 0", "0.56 0 0 4.5 easeInSine", t(end + 0.2) + " 0 0 4.5", t(end + 0.33) + " 0 0 0 easeInSine"},
            cat(new String[]{"gate", "position", "0.0 0 0 0", t(LOOP_START) + " 0 0 0"}, gate),
            cat(new String[]{"right_arm", "position", "0.0 " + GRIP, "0.14 -2.8 -1.4 -1.4", "0.32 -2.7 -0.9 -3.2", "0.43 -3.6 2.9 -3.2 easeOutSine", "0.56 -3.6 2.9 1.3 easeInSine",
                "0.63 -3.9 2.6 0.6", t(LOOP_START) + " " + HAND}, pos),
            cat(new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.32 -102 -26 0", "0.43 -108 -30 0", "0.56 -106 -28 0", t(LOOP_START) + " " + HAND_ROT}, rot),
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});


        // raised from the hip into the shoulder, bolt pushed shut on the way
        anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -8 -8 16 easeOutSine", "0.6 -10 -7 15", "0.7 -3 -4 9", "0.92 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.4 -0.6 0.4 easeOutSine", "0.6 0.4 0 -0.8", "0.7 0.2 -0.5 -0.2", "0.92 0 0 0"},
            new String[]{"bolt", "rotation", "0.0 0 0 70", "0.58 0 0 70", "0.68 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 4.5", "0.4 0 0 4.5", "0.58 0 0 0 easeInSine"},
            new String[]{"right_arm", "position", "0.0 -3.6 2.9 1.3", "0.4 -3.6 2.9 1.3", "0.58 -3.6 2.9 -3.2 easeInSine", "0.68 -2.7 -0.9 -3.2 easeInSine", "0.9 " + GRIP},
            new String[]{"right_arm", "rotation", "0.0 -106 -28 0", "0.58 -108 -30 0", "0.68 -102 -22 0", "0.9 " + GRIP_ROT},
            new String[]{"left_arm", "rotation", LEFT_ROT}, new String[]{"left_arm", "position", LEFT});

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
