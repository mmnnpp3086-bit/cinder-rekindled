import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Lercker (idle, fire, reload, equip); sister of the PPR.
 * Usage: java -cp gson.jar tools/lercker/GenLerckerAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * cap: charging handle at the rear, position z +STROKE = pulled back. bolt: slide in the slot, z +BOLT = back. stock: z STOCK_IN = pushed in.
 * Keyframe: time x y z [easing]
 *
 * Reload, 3 s, always the same (CinderGuns.LERCKER and StagedReload must match): a jerk of the gun and the old magazine falls out of the grip
 * by itself (DROP), the left hand brings a new one from the chest that clicks in at INSERT, takes the cap, pulls it back (PULL to BACK) and
 * lets go at RELEASE: the cap jumps forward on its own, the rounds count.
 */
public class GenLerckerAnimations {
    static final String GRIP = "-0.5 -2.9 0.2", GRIP_ROT = "-100 0 0";
    /** Lercker Elite: foregrip further in front, magazine twice as long (held at its new floor plate), no sliding stock. Same times. */
    static boolean ELITE;
    static final String LEFT_ROT = "-60 30 92.5";
    static String LEFT = "0.2 -2.2 -10.6";
    static double HOLD_Y, HOLD_Z;
    static final double STROKE = 3, BOLT = 3.8, DROP = 0.4, INSERT = 1.4, PULL = 1.96, BACK = 2.24, RELEASE = 2.36, STOCK_IN = -6.1, STOCK_FROM = 0.36, STOCK_OUT = 0.6;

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
        write(a[0], "lercker");
        ELITE = true; LEFT = "0.2 -2.2 -14"; HOLD_Y = -6; HOLD_Z = 0.85;
        write(a[0], "lercker_elite");
    }

    static void write(String dir, String name) throws Exception {
        String[] rightRot = {"right_arm", "rotation", GRIP_ROT}, rightPos = {"right_arm", "position", GRIP};
        String[] leftRot = {"left_arm", "rotation", LEFT_ROT}, leftPos = {"left_arm", "position", LEFT};
        ANIMS = new JsonObject();
        // everything the other animations move has its rest pose here: a cancelled reload always ends with the cap in front and the magazine in
        anim("idle", 0, true, new String[]{"cap", "position", "0 0 0"}, new String[]{"bolt", "position", "0 0 0"},
            new String[]{"magazine", "position", "0 0 0"}, new String[]{"magazine", "rotation", "0 0 0"},
            ELITE ? null : new String[]{"stock", "position", "0 0 0"}, rightRot, rightPos, leftRot, leftPos);

        // 0.5 s between shots; the cap stays where it is, only the small bolt slide runs back and forth
        anim("fire", 0.4, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.05 -4.5 0.6 1 easeOutSine", "0.2 0.5 0 0", "0.36 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.05 0 0.3 2.6 easeOutSine", "0.2 0 0 0.1", "0.36 0 0 0"},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.05 0 0 " + t(BOLT) + " easeOutSine", "0.08 0 0 " + t(BOLT) + " linear", "0.16 0 0 0 easeInSine"},
            rightRot, rightPos, leftRot, leftPos);

        // the gun is lifted towards the middle of the picture so that the magazine well stays in sight; for the cap its rear end turns into view
        String view = "-12 -36 -22", viewPos = "2 7 -6.4", rear = "-9 -44 -15", rearPos = "-1 6.2 -8.5";
        String in = t(INSERT), pull = t(PULL), back = t(BACK), go = t(RELEASE);
        // hand below the floor plate of the magazine, forearm towards the chest; hand around the cap from the left and behind
        String hold = "-115 22 12", take = "-138 -16 0", cap = "2.5 0.7 7.2";
        double c = 7.2 + STROKE;
        anim("reload", 3.0, false,
            new String[]{"root", "rotation", "0.0 0 0 0",
                // swings up, then jerks down and stops dead: that throws the magazine out
                t(DROP - 0.04) + " -22 -26 -10", t(DROP + 0.07) + " -4 -29 -13 easeInQuad", "0.68 -12 -32 -13 easeOutSine",
                "0.96 " + view, "1.26 -12 -36 -23", in + " -18 -35 -19 easeInSine", "1.52 -9 -37 -24 easeOutSine", "1.6 -10 -34 -22",
                t(PULL - 0.04) + " " + rear, back + " -12 -47 -18 easeInSine", go + " -12 -47 -18", t(RELEASE + 0.07) + " -6 -42 -12 easeOutSine", t(RELEASE + 0.2) + " " + rear, "2.86 0.8 0.4 1", "2.98 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0",
                t(DROP - 0.04) + " 2 9 -6", t(DROP + 0.07) + " 2 5.8 -6 easeInQuad", "0.68 2 7 -6 easeOutSine",
                "0.96 " + viewPos, "1.26 2 6.8 -6.4", in + " 2 8.2 -6.4 easeInSine", "1.52 2 6.6 -6.4 easeOutSine", "1.6 2 6.6 -6.6",
                t(PULL - 0.04) + " " + rearPos, back + " -0.4 6 -7.9 easeInSine", go + " -0.4 6 -7.9", t(RELEASE + 0.07) + " -1.4 6.4 -9.6 easeOutSine", t(RELEASE + 0.2) + " " + rearPos, "2.86 0 -0.2 0.2", "2.98 0 0 0"},
            // pulled back with the hand; released it hits the front, bounces once and settles
            new String[]{"cap", "position", "0.0 0 0 0", pull + " 0 0 0", back + " 0 0 " + t(STROKE) + " easeInSine", go + " 0 0 " + t(STROKE),
                t(RELEASE + 0.05) + " 0 0 0 easeInQuad", t(RELEASE + 0.1) + " 0 0 0.6 easeOutSine", t(RELEASE + 0.16) + " 0 0 0 easeInSine"},
            // falls freely and turns a little, far below the picture; from there it jumps into the hand at the chest
            new String[]{"magazine", "position", "0.0 0 0 0", t(DROP) + " 0 0 0", t(DROP + 0.14) + " 0 -6.8 0.96 easeInQuad", t(DROP + 0.44) + " 1 -58 1 easeInQuad", t(DROP + 0.45) + " 8 -26 12 linear",
                "0.88 8 -24 12", "1.2 0.6 -9.6 1.4 easeOutSine", "1.28 0 -6.8 0.96", in + " 0 0 0 easeInQuad"},
            new String[]{"magazine", "rotation", "0.0 0 0 0", t(DROP + 0.14) + " 0 0 0", t(DROP + 0.44) + " -80 0 30 linear", t(DROP + 0.45) + " -20 0 -35 linear",
                "0.88 -20 0 -35", "1.2 -4 0 -4 easeOutSine", "1.28 0 0 0", in + " 0 0 0"},
            new String[]{"left_arm", "position", "0.0 " + LEFT, "0.14 5.5 -8 -7", "0.36 9 -18 4", "0.7 " + hold(8.3, -33, 12), "0.88 " + hold(8.3, -31, 11.4), "1.2 " + hold(0.9, -16.8, 1.6) + " easeOutSine", "1.28 " + hold(0.3, -14, 1.1), in + " " + hold(0.3, -7.2, 0.1) + " easeInQuad", "1.46 " + hold(0.4, -7.4, 0.1),
                "1.62 5.5 -11 5", "1.8 5.5 -4 9.5", t(PULL - 0.04) + " " + cap, pull + " " + cap, back + " 2.5 0.7 " + t(c) + " easeInSine", go + " 2.5 0.7 " + t(c),
                // opens and stays behind when the cap jumps
                t(RELEASE + 0.08) + " 4.4 0.4 " + t(c + 0.8) + " easeOutSine", t(RELEASE + 0.24) + " 7 -8 3", "2.88 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.3 -92 24 44", "0.7 " + hold, "1.46 " + hold, "1.84 " + take, t(RELEASE + 0.08) + " " + take, "2.88 " + LEFT_ROT},
            // the forearm drops while the gun is held up, so that its end stays out of the picture
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.1 " + GRIP_ROT, "0.36 -138 -8 0", "2.5 -138 -8 0", "2.8 " + GRIP_ROT}, rightPos);

        // raised with the stock pushed in, the butt end turned into view: the left hand pulls the rear grip out until it clicks (STOCK_OUT,
        // the sound geraet_06/equip has its click there), then into the shoulder. Same as the PPR
        String from = t(STOCK_FROM), out = t(STOCK_OUT);
        // Elite: only a quick look at the right side of the gun, both hands stay where they are
        if (ELITE) anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -50 -20 20", "0.26 14 66 10 easeOutSine", "0.56 10 76 6", "0.84 1.2 -1 0", "0.94 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -14 0", "0.26 0 3 -9.5 easeOutSine", "0.56 2 3.8 -9.5", "0.84 0 -0.2 0.3", "0.94 0 0 0"},
            new String[]{"cap", "position", "0 0 0"}, leftRot, leftPos, rightPos,
            // the forearm drops meanwhile, otherwise it would cover the side of the gun
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.24 -168 -8 0", "0.58 -168 -8 0", "0.86 " + GRIP_ROT});
        else anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -50 -20 20", "0.3 -10 38 -12 easeOutSine", from + " -9 40 -12", out + " -5 34 -10 easeInSine", t(STOCK_OUT + 0.05) + " -9 40 -14 easeOutSine", "0.84 1.2 -1 0", "0.94 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -14 0", "0.3 -3 0.5 -12 easeOutSine", from + " -3 0.6 -12.4", out + " -2.6 0.6 -11 easeInSine", t(STOCK_OUT + 0.05) + " -2.6 0.4 -9.6 easeOutSine", "0.84 0 -0.2 0.3", "0.94 0 0 0"},
            new String[]{"stock", "position", "0.0 0 0 " + t(STOCK_IN), from + " 0 0 " + t(STOCK_IN), out + " 0 0 0 easeInSine", t(STOCK_OUT + 0.03) + " 0 0 -0.35 easeOutSine", t(STOCK_OUT + 0.07) + " 0 0 0"},
            new String[]{"cap", "position", "0 0 0"},
            new String[]{"left_arm", "position", "0.0 5 -10 6", "0.28 1.2 -3.6 " + t(15.4 + STOCK_IN) + " easeOutSine", from + " 1.2 -3.6 " + t(15.4 + STOCK_IN), out + " 1.2 -3.6 15.4 easeInSine", "0.68 3 -5 13", "0.9 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.28 -70 10 70", "0.66 -70 10 70", "0.9 " + LEFT_ROT},
            rightRot, rightPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(dir, name + ".animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
