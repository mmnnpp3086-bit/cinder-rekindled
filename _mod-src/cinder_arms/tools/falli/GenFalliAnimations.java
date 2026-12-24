import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Falli (idle, fire, reload, equip).
 * Usage: java -cp gson.jar tools/falli/GenFalliAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * charging_handle: position z +5 = locked back. Keyframe: time x y z [easing]
 *
 * Reload, 2.8 s, always the same (CinderGuns.FALLI and StagedReload must match): the left hand locks the charging handle back (0.52),
 * takes the magazine out (0.92), brings a new one that clicks in at 1.72 = the rounds count, and slaps the handle at 2.2: it jumps forward.
 */
public class GenFalliAnimations {
    static final String GRIP = "-0.5 -2.8 1.4", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 -0.2 -17", LEFT_ROT = "-60 30 92.5";
    static final double PULLED = 5, INSERT = 1.72, SLAP = 2.2;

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

    public static void main(String[] a) throws Exception {
        String[] rightRot = {"right_arm", "rotation", GRIP_ROT}, rightPos = {"right_arm", "position", GRIP};
        String[] leftRot = {"left_arm", "rotation", LEFT_ROT}, leftPos = {"left_arm", "position", LEFT};
        // everything the other animations move has its rest pose here, otherwise GeckoLib would let it glide back
        anim("idle", 0, true, new String[]{"charging_handle", "position", "0 0 0"}, new String[]{"magazine", "position", "0 0 0"}, new String[]{"magazine", "rotation", "0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        // 350 rounds per minute: the next shot restarts this after 0.15 or 0.2 s, so nearly everything is over by then.
        // Short kick, the handle runs back and forth once with the bolt.
        anim("fire", 0.3, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.04 -2.2 0.4 0.6 easeOutSine", "0.14 0.2 0 0", "0.28 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.04 0 0.1 2 easeOutSine", "0.14 0 0 0.1", "0.28 0 0 0"},
            new String[]{"charging_handle", "position", "0.0 0 0 0", "0.05 0 0 4.2 easeOutSine", "0.11 0 0 0 easeInSine"},
            rightRot, rightPos, leftRot, leftPos);

        // the root turns the left side of the gun towards the player and stays there until the slap
        String view = "-13 -14 -30", viewPos = "-0.6 1.6 -1";
        String sl = t(SLAP);
        anim("reload", 2.8, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.28 " + view, "0.36 " + view, "0.52 -9 -15 -32", "0.62 " + view,
                "0.82 -14 -12 -26", "0.94 -8 -15 -34", "1.3 -11 -13 -30", "1.6 -12 -13 -29", t(INSERT) + " -18 -12 -26 easeInSine", "1.84 -12 -14 -30", "2.1 " + view,
                sl + " " + view, "2.25 -7 -23 -40 easeOutSine", "2.4 -14 -11 -26", "2.62 1.5 0.5 1", "2.78 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.28 " + viewPos, "0.36 " + viewPos, "0.52 -0.6 1.5 0.2", "0.62 " + viewPos,
                "0.94 -0.6 1.1 -1", "1.6 -0.6 1.5 -1", t(INSERT) + " -0.6 2.4 -1 easeInSine", "1.84 " + viewPos,
                sl + " " + viewPos, "2.25 -1.4 1.2 -1.8 easeOutSine", "2.4 -0.5 1.7 -0.8", "2.62 0 -0.2 0.3", "2.78 0 0 0"},
            // locked back at 0.52, forward within one or two frames of the slap
            new String[]{"charging_handle", "position", "0.0 0 0 0", "0.36 0 0 0", "0.5 0 0 " + t(PULLED + 0.4) + " easeInSine", "0.55 0 0 " + t(PULLED), sl + " 0 0 " + t(PULLED), t(SLAP + 0.04) + " 0 0 0 linear"},
            // out: rocks forward, then down and away; in: the same way back with a fresh one
            new String[]{"magazine", "position", "0.0 0 0 0", "0.84 0 0 0", "0.94 0.2 -1.6 -0.4 easeInSine", "1.16 5 -17 6 easeInSine", "1.28 4 -18 5", "1.54 0.6 -3.2 -0.8 easeOutSine", "1.6 0.3 -2.2 -0.5", t(INSERT) + " 0 0 0 easeInSine"},
            new String[]{"magazine", "rotation", "0.0 0 0 0", "0.76 0 0 0", "0.86 -9 0 0", "0.94 -10 0 0", "1.16 -22 0 20 easeInSine", "1.28 -20 0 18", "1.54 -10 0 2 easeOutSine", "1.6 -8 0 0", t(INSERT) + " 0 0 0 easeInSine"},
            new String[]{"left_arm", "position", "0.0 " + LEFT, "0.12 4 -0.4 -14.5", "0.28 3.6 0.5 -10.4", "0.36 3 0.6 -10", "0.5 3 0.6 -4.6 easeInSine", "0.55 3.1 0.5 -5",
                "0.66 3.6 -3 -5", "0.76 1.6 -5.6 -6.4", "0.84 1.6 -5.6 -6.6", "0.94 1.8 -7.2 -7 easeInSine", "1.16 6.6 -22.6 -0.4 easeInSine", "1.28 5.6 -23.6 -1.4", "1.54 2.2 -8.8 -7.4 easeOutSine", "1.6 1.9 -7.8 -7", t(INSERT) + " 1.6 -5.6 -6.5 easeInSine",
                // wind up high above the handle, then the slap goes right through it
                "1.82 3 -5 -6", "2.0 6.6 3 -5.4", "2.11 7.2 4.6 -5 easeOutSine", sl + " 3 1.4 -5.4 easeInQuad", "2.26 3 -1.8 -7.6 linear", "2.38 4 -2.4 -11.5 easeOutSine", "2.6 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -56 30 78", "0.55 -50 30 78", "0.76 -62 35 70", "1.72 -62 35 70", "2.0 -66 40 72", "2.11 -72 44 66", sl + " -52 34 84 easeInQuad", "2.26 -48 32 92 linear", "2.6 " + LEFT_ROT},
            rightRot, rightPos);

        // raised from the hip
        anim("equip", 0.75, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -6 -3 5 easeOutSine", "0.58 1.5 0 0", "0.72 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.2 0.5 0.6 easeOutSine", "0.58 0 -0.3 -0.2", "0.72 0 0 0"},
            new String[]{"charging_handle", "position", "0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0], "falli.animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
