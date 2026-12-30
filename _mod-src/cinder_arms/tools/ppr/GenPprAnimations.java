import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the PPR (idle, fire, reload, equip).
 * Usage: java -cp gson.jar tools/ppr/GenPprAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * slide: barrel, sleeve, front sight and everything on the muzzle, position z +STROKE = locked back. stock: z STOCK_IN = pushed in.
 * Keyframe: time x y z [easing]
 *
 * Reload, 2.6 s, always the same (CinderGuns.PPR and StagedReload must match): the left hand pulls the barrel back until it locks (LOCK),
 * a jerk of the gun and the old magazine falls out of the grip by itself (DROP), the left hand brings a new one from the chest that
 * clicks in at INSERT = the rounds count, the hand goes away, and at RELEASE the barrel jumps forward on its own.
 */
public class GenPprAnimations {
    static final String GRIP = "-0.5 -2.9 0.4", GRIP_ROT = "-100 0 0";
    /** PPR Cutter: the left hand rests on the folding grip, holds the magazine at its bend; the grip is folded out when the gun is raised. Same times. */
    static boolean CUTTER;
    static final String LEFT_ROT = "-60 30 92.5";
    static String LEFT = "0 -0.3 -7.6";
    static double HOLD_Y, HOLD_Z;
    /** Folding grip laid back below the rail. */
    static final String FOLDED = "90 0 0", FOLDED_POS = "0 -0.75 0";
    static final double STROKE = 5.2, LOCK = 0.44, DROP = 0.66, INSERT = 1.64, RELEASE = 2.06, STOCK_IN = -8.6, STOCK_FROM = 0.36, STOCK_OUT = 0.6;

    static JsonObject ANIMS = new JsonObject();

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    static void anim(String name, double length, boolean loop, String[]... keys) {
        JsonObject a = new JsonObject(), bones = new JsonObject();
        if (loop) a.addProperty("loop", true); else a.addProperty("animation_length", length);
        for (String[] k : keys) {
            if (k == null) continue;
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
    /** Finger tip on the magazine: the normal one plus the way to the place where the other magazine is held. */
    static String hold(double x, double y, double z) { return t(x) + " " + t(y + HOLD_Y) + " " + t(z + HOLD_Z); }
    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }

    public static void main(String[] a) throws Exception {
        write(a[0], "ppr");
        CUTTER = true; LEFT = "0.2 -2.7 -12.2"; HOLD_Y = -4.3; HOLD_Z = -0.7;
        write(a[0], "ppr_cutter");
    }

    static void write(String dir, String name) throws Exception {
        String[] rightRot = {"right_arm", "rotation", GRIP_ROT}, rightPos = {"right_arm", "position", GRIP};
        String[] leftRot = {"left_arm", "rotation", LEFT_ROT}, leftPos = {"left_arm", "position", LEFT};
        ANIMS = new JsonObject();
        // everything the other animations move has its rest pose here: a cancelled reload always ends with the barrel in front and the magazine in
        anim("idle", 0, true, new String[]{"slide", "position", "0 0 0"}, new String[]{"magazine", "position", "0 0 0"}, new String[]{"magazine", "rotation", "0 0 0"},
            CUTTER ? null : new String[]{"stock", "position", "0 0 0"}, CUTTER ? new String[]{"foregrip", "rotation", "0 0 0"} : null,
            CUTTER ? new String[]{"foregrip", "position", "0 0 0"} : null, rightRot, rightPos, leftRot, leftPos);

        // 0.15 s between shots: the barrel runs back and forth once and is in front again before the next shot restarts this
        anim("fire", 0.3, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.04 -3 0.5 0.8 easeOutSine", "0.14 0.3 0 0", "0.28 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.04 0 0.2 2.2 easeOutSine", "0.14 0 0 0.1", "0.28 0 0 0"},
            new String[]{"slide", "position", "0.0 0 0 0", "0.045 0 0 4.8 easeOutSine", "0.065 0 0 4.8 linear", "0.135 0 0 0 easeInSine"},
            rightRot, rightPos, leftRot, leftPos);

        // the gun is lifted towards the middle of the picture so that the magazine well stays in sight
        String view = "-12 -36 -22", viewPos = "2 7 -6.4", drop = t(DROP), in = t(INSERT), go = t(RELEASE);
        // hand below the floor plate of the magazine, forearm towards the chest
        String hold = "-115 22 12";
        anim("reload", 2.6, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.22 -8 -10 -14", t(LOCK) + " -3 -13 -17 easeInSine",
                // swings up, then jerks down and stops dead: that throws the magazine out
                t(DROP - 0.02) + " -22 -28 -10", t(DROP + 0.08) + " -4 -30 -13 easeInQuad", "0.92 -12 -32 -13 easeOutSine",
                "1.2 " + view, "1.5 -12 -36 -23", in + " -18 -35 -19 easeInSine", "1.76 -9 -37 -24 easeOutSine", "1.94 " + view,
                go + " " + view, t(RELEASE + 0.07) + " -8 -39 -25 easeOutSine", "2.24 -11 -22 -17", "2.46 1.2 0.4 1", "2.58 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.22 0.6 2 -1.4", t(LOCK) + " 0.8 2.2 0.2 easeInSine",
                t(DROP - 0.02) + " 2 9 -6", t(DROP + 0.08) + " 2 5.8 -6 easeInQuad", "0.92 2 7 -6 easeOutSine",
                "1.2 " + viewPos, "1.5 2 6.8 -6.4", in + " 2 8.2 -6.4 easeInSine", "1.76 2 6.6 -6.4 easeOutSine", "1.94 " + viewPos,
                go + " " + viewPos, t(RELEASE + 0.07) + " 3 6.9 -7.8 easeOutSine", "2.24 1.6 4.8 -4.5", "2.46 0 -0.2 0.2", "2.58 0 0 0"},
            // locked back with a little play; released it hits the front, bounces once and settles
            new String[]{"slide", "position", "0.0 0 0 0", "0.24 0 0 0", t(LOCK) + " 0 0 " + t(STROKE + 0.45) + " easeInSine", "0.5 0 0 " + t(STROKE), go + " 0 0 " + t(STROKE),
                t(RELEASE + 0.06) + " 0 0 0 easeInQuad", t(RELEASE + 0.11) + " 0 0 0.8 easeOutSine", t(RELEASE + 0.17) + " 0 0 0 easeInSine"},
            // falls freely and turns a little, far below the picture; from there it jumps into the hand at the chest
            new String[]{"magazine", "position", "0.0 0 0 0", drop + " 0 0 0", t(DROP + 0.14) + " 0 -6.8 -0.5 easeInQuad", t(DROP + 0.44) + " 1 -58 -3 easeInQuad", t(DROP + 0.45) + " 8 -26 12 linear",
                "1.12 8 -24 12", "1.44 0.6 -9.6 -0.9 easeOutSine", "1.52 0 -6.8 -0.5", in + " 0 0 0 easeInQuad"},
            new String[]{"magazine", "rotation", "0.0 0 0 0", t(DROP + 0.14) + " 0 0 0", t(DROP + 0.44) + " -80 0 30 linear", t(DROP + 0.45) + " -20 0 -35 linear",
                "1.12 -20 0 -35", "1.44 -4 0 -4 easeOutSine", "1.52 0 0 0", in + " 0 0 0"},
            new String[]{"left_arm", "position", "0.0 " + LEFT, "0.1 3 -1 -8.4", "0.2 2 1.2 -8.6", "0.24 1.8 1.3 -8.6", t(LOCK) + " 1.8 1.3 " + t(-8.6 + STROKE + 0.45) + " easeInSine", "0.5 1.9 1.2 " + t(-8.6 + STROKE),
                "0.6 5.5 -5 -1", "0.78 9 -18 4", "0.95 " + hold(8.3, -33, 12), "1.12 " + hold(8.3, -31, 11.4), "1.44 " + hold(0.9, -16.6, -1.6) + " easeOutSine", "1.52 " + hold(0.3, -13.8, -1.3), in + " " + hold(0.3, -7, -0.8) + " easeInQuad", "1.7 " + hold(0.4, -7.2, -0.8),
                // well away from the gun when the barrel jumps
                "1.9 6.5 -13 1", "2.02 8 -15 1", "2.18 8 -13 -1", "2.5 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.2 -56 28 72", "0.5 -52 28 72", "0.6 -92 24 44", "0.95 " + hold, "1.7 " + hold, "2.02 -95 25 25", "2.5 " + LEFT_ROT},
            // the forearm drops while the gun is held up, so that its end stays out of the picture
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.4 " + GRIP_ROT, "0.64 -138 -8 0", "2.16 -138 -8 0", "2.44 " + GRIP_ROT}, rightPos);

        // raised with the stock pushed in, the butt end turned into view: the left hand pulls the rear grip out until it clicks (STOCK_OUT,
        // the sound geraet_06/equip has its click there), then into the shoulder. As long as the other rifles take (0.95 s)
        String from = t(STOCK_FROM), out = t(STOCK_OUT);
        // Cutter: raised with the grip folded back below the rail, the left hand swings it down until it clicks at the same moment
        if (CUTTER) anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -50 -20 20", "0.3 -8 -50 -20 easeOutSine", from + " -8 -51 -21", out + " -13 -48 -17 easeInSine", t(STOCK_OUT + 0.05) + " -9 -51 -20 easeOutSine", "0.84 1.2 -1 0", "0.94 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -14 0", "0.3 1.5 7 -9 easeOutSine", from + " 1.5 7 -9", out + " 1.5 6.2 -9 easeInSine", t(STOCK_OUT + 0.05) + " 1.5 6.8 -9 easeOutSine", "0.84 0 -0.2 0.3", "0.94 0 0 0"},
            new String[]{"foregrip", "rotation", "0.0 " + FOLDED, from + " " + FOLDED, out + " 0 0 0 easeInSine", t(STOCK_OUT + 0.04) + " -7 0 0 easeOutSine", t(STOCK_OUT + 0.08) + " 0 0 0"},
            new String[]{"foregrip", "position", "0.0 " + FOLDED_POS, from + " " + FOLDED_POS, "0.48 0 -0.3 0", out + " 0 0 0"},
            new String[]{"slide", "position", "0 0 0"},
            new String[]{"left_arm", "position", "0.0 5 -12 0", "0.28 1.2 -3 -7.4 easeOutSine", from + " 1 -2.6 -7.4", "0.5 0.6 -5.6 -9 linear", out + " 0.3 -5 -12 easeOutSine", "0.7 0.3 -5 -12", "0.9 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -120 20 30", from + " -120 20 30", out + " -120 20 30", "0.7 -110 20 40", "0.9 " + LEFT_ROT}, rightPos,
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.26 -138 -8 0", "0.62 -138 -8 0", "0.88 " + GRIP_ROT});
        else anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -50 -20 20", "0.3 -10 38 -12 easeOutSine", from + " -9 40 -12", out + " -5 34 -10 easeInSine", t(STOCK_OUT + 0.05) + " -9 40 -14 easeOutSine", "0.84 1.2 -1 0", "0.94 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -14 0", "0.3 -3 0.5 -12 easeOutSine", from + " -3 0.6 -12.4", out + " -2.6 0.6 -11 easeInSine", t(STOCK_OUT + 0.05) + " -2.6 0.4 -9.6 easeOutSine", "0.84 0 -0.2 0.3", "0.94 0 0 0"},
            new String[]{"stock", "position", "0.0 0 0 " + t(STOCK_IN), from + " 0 0 " + t(STOCK_IN), out + " 0 0 0 easeInSine", t(STOCK_OUT + 0.03) + " 0 0 -0.35 easeOutSine", t(STOCK_OUT + 0.07) + " 0 0 0"},
            new String[]{"slide", "position", "0 0 0"},
            new String[]{"left_arm", "position", "0.0 5 -10 6", "0.28 1.2 -3.6 9.6 easeOutSine", from + " 1.2 -3.6 9.6", out + " 1.2 -3.6 18.2 easeInSine", "0.68 3 -4 16", "0.9 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -70 10 70", "0.66 -70 10 70", "0.9 " + LEFT_ROT},
            rightRot, rightPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(dir, name + ".animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
