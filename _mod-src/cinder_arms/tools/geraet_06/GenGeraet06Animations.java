import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Gerät 06 (idle, fire, reload, equip).
 * Usage: java -cp gson.jar tools/geraet_06/GenGeraet06Animations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * charging_handle: position z +5 = locked back. Keyframe: time x y z [easing]
 *
 * Reload, 2.8 s, always the same (CinderGuns.GERAET_06 and StagedReload must match): the left hand locks the charging handle back (0.52),
 * takes the magazine out (0.92), brings a new one that clicks in at 1.72 = the rounds count, and slaps the handle at 2.2: it jumps forward.
 */
public class GenGeraet06Animations {
    static final String GRIP = "-0.5 -2.8 1.4", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 -0.3 -10.6", LEFT_ROT = "-60 30 92.5";
    static final double PULLED = 5, INSERT = 1.72, SLAP = 2.2, PUSHED_IN = -8, STOCK_FROM = 0.36, STOCK_OUT = 0.6;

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
/**
 * Pulls the stock out from start to end, z -8 = pushed in. The two front pieces of the rods stay in the guides until they are taken along;
 * many linear keys, so all three pieces fit together at any time.
 */
static String[] slide(String bone, double start, double end, double limit) {
    List<String> k = new ArrayList<>(List.of(bone, "position", "0.0 0 0 " + t(Math.max(PUSHED_IN, limit))));
    int steps = 12;
    for (int i = 0; i <= steps; i++) {
        double f = i / (double) steps;
        k.add(t(start + (end - start) * f) + " 0 0 " + t(Math.max(PUSHED_IN * (1 - f * f * (2.2 - 1.2 * f)), limit)) + " linear");
    }
    return k.toArray(new String[0]);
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
            new String[]{"stock", "position", "0 0 0"}, new String[]{"stock_rods_2", "position", "0 0 0"}, new String[]{"stock_rods_1", "position", "0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        // semi-automatic, 0.25 s between shots: a hard kick like the Musket has, the handle runs back and forth once with the bolt.
        // The vents blow at the same time, that is not animated here (client/VentAir)
        anim("fire", 0.4, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.04 -4.2 0.6 1 easeOutSine", "0.17 0.5 0 0", "0.26 -0.1 0 0", "0.36 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.04 0 0.3 3.4 easeOutSine", "0.17 0 -0.1 -0.2", "0.26 0 0 0"},
            new String[]{"charging_handle", "position", "0.0 0 0 0", "0.05 0 0 4.6 easeOutSine", "0.13 0 0 0 easeInSine"},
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
            new String[]{"magazine", "position", "0.0 0 0 0", "0.84 0 0 0", "0.94 0.2 -1.6 -0.4 easeInSine", "1.16 5 -19 6 easeInSine", "1.28 4 -20 5", "1.54 0.6 -3.2 -0.8 easeOutSine", "1.6 0.3 -2.2 -0.5", t(INSERT) + " 0 0 0 easeInSine"},
            new String[]{"magazine", "rotation", "0.0 0 0 0", "0.76 0 0 0", "0.86 -9 0 0", "0.94 -10 0 0", "1.16 -22 0 20 easeInSine", "1.28 -20 0 18", "1.54 -10 0 2 easeOutSine", "1.6 -8 0 0", t(INSERT) + " 0 0 0 easeInSine"},
            new String[]{"left_arm", "position", "0.0 " + LEFT, "0.12 4 -0.4 -9", "0.28 3.6 1 -6", "0.36 3 1.1 -5.6", "0.5 3 1.1 -0.2 easeInSine", "0.55 3.1 1 -0.6",
                "0.66 3.6 -3.5 -1.6", "0.76 1.6 -7.4 -4.4", "0.84 1.6 -7.4 -4.6", "0.94 1.8 -9 -5 easeInSine", "1.16 6.6 -24.4 1.6 easeInSine", "1.28 5.6 -25.4 0.6", "1.54 2.2 -10.6 -5.4 easeOutSine", "1.6 1.9 -9.6 -5", t(INSERT) + " 1.6 -7.4 -4.5 easeInSine",
                // wind up high above the handle, then the slap goes right through it
                "1.82 3 -5.5 -2.6", "2.0 6.6 3 -1", "2.11 7.2 4.6 -0.6 easeOutSine", sl + " 3 1.4 -1 easeInQuad", "2.26 3 -1.8 -3.2 linear", "2.38 4 -2.4 -7 easeOutSine", "2.6 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -56 30 78", "0.55 -50 30 78", "0.76 -62 35 70", "1.72 -62 35 70", "2.0 -66 40 72", "2.11 -72 44 66", sl + " -52 34 84 easeInQuad", "2.26 -48 32 92 linear", "2.6 " + LEFT_ROT},
            rightRot, rightPos);

        // raised with the stock pushed in, the butt end turned into view: the left hand pulls the shoulder plate out until it clicks (STOCK_OUT,
        // the sound geraet_06/equip has its click there), a short jerk, then into the shoulder. As long as the other rifles take (0.95 s)
        String out = t(STOCK_OUT);
        anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -50 -20 20", "0.3 -10 38 -12 easeOutSine", t(STOCK_FROM) + " -9 40 -12", out + " -5 34 -10 easeInSine", t(STOCK_OUT + 0.05) + " -9 40 -14 easeOutSine", "0.84 1.2 -1 0", "0.94 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -14 0", "0.3 -3 0.5 -12 easeOutSine", t(STOCK_FROM) + " -3 0.6 -12.4", out + " -2.6 0.6 -11 easeInSine", t(STOCK_OUT + 0.05) + " -2.6 0.4 -9.6 easeOutSine", "0.84 0 -0.2 0.3", "0.94 0 0 0"},
            slide("stock", STOCK_FROM, STOCK_OUT, PUSHED_IN), slide("stock_rods_2", STOCK_FROM, STOCK_OUT, -6.2), slide("stock_rods_1", STOCK_FROM, STOCK_OUT, -3.4),
            new String[]{"charging_handle", "position", "0 0 0"},
            new String[]{"left_arm", "position", "0.0 5 -8 6", "0.28 2.2 0.4 9 easeOutSine", t(STOCK_FROM) + " 2.2 0.4 9", out + " 2.2 0.4 17 easeInSine", "0.68 3 -0.6 15", "0.9 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -60 10 80", "0.66 -60 10 80", "0.9 " + LEFT_ROT},
            rightRot, rightPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0], "geraet_06.animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
