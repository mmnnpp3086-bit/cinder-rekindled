import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the VSS (idle, fire, reload, equip).
 * Usage: java -cp gson.jar tools/vss/GenVssAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm / left_arm position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * charging_handle: position z +2.6 = pulled back. Keyframe: time x y z [easing]
 *
 * Reload, 3 s, always the same (CinderGuns.VSS and StagedReload must match): the left hand rocks the magazine out (0.5),
 * brings a new one that clicks in at 1.5 = the rounds count, goes back to the handguard; the right hand pulls the charging handle
 * back (2.1) and lets go at 2.36, the handle jumps forward.
 */
public class GenVssAnimations {
    static final String GRIP = "-0.5 -2.9 1.7", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 -0.3 -14.5", LEFT_ROT = "-60 30 92.5";
    static final double PULLED = 2.6, OUT = 0.5, INSERT = 1.5, PULL = 2.1, RELEASE = 2.36;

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

        // heavy kick (recoil of the Black Powder Revolver), over before the next shot (0.5 s); the handle runs back and forth once with the bolt
        // a new shot is possible after 0.15 s, so the kick is short and the handle is back by then
        anim("fire", 0.3, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.04 -3.5 0.6 0.9 easeOutSine", "0.14 0.4 -0.1 0", "0.28 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.04 0 0.2 2.4 easeOutSine", "0.14 0 0 -0.1", "0.28 0 0 0"},
            new String[]{"charging_handle", "position", "0.0 0 0 0", "0.05 0 0 2.6 easeOutSine", "0.13 0 0 0 easeInSine"},
            rightRot, rightPos, leftRot, leftPos);

        // first the magazine side towards the player, then rolled over so that the handle on the right comes up
        String view = "-13 -14 -26", viewPos = "-0.6 1.8 -1", bolt = "-9 15 30", boltPos = "-2 1.6 -3";
        String in = t(INSERT), pull = t(PULL), go = t(RELEASE);
        double hx = -3.3, hy = 1.7, hz = -7;
        String handle = t(hx) + " " + t(hy) + " " + t(hz), handleBack = t(hx) + " " + t(hy) + " " + t(hz + PULLED);
        anim("reload", 3.0, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.3 " + view, "0.42 " + view, t(OUT + 0.06) + " -8 -16 -31", "0.9 -11 -13 -27", "1.36 -12 -13 -26",
                in + " -18 -12 -23 easeInSine", "1.62 -12 -14 -27 easeOutSine", "1.94 " + bolt, pull + " -6 13 34 easeInSine", go + " -6 13 34", t(RELEASE + 0.07) + " -11 16 28 easeOutSine", "2.56 " + bolt, "2.86 1.2 0.4 -1", "2.98 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.3 " + viewPos, "0.42 " + viewPos, t(OUT + 0.06) + " -0.6 1.1 -1", "1.36 -0.6 1.5 -1",
                in + " -0.6 2.5 -1 easeInSine", "1.62 " + viewPos + " easeOutSine", "1.94 " + boltPos, pull + " -2 1.4 -2 easeInSine", go + " -2 1.4 -2", t(RELEASE + 0.07) + " -2 1.7 -3.7 easeOutSine", "2.56 " + boltPos, "2.86 0 -0.2 0.3", "2.98 0 0 0"},
            new String[]{"charging_handle", "position", "0.0 0 0 0", "1.96 0 0 0", pull + " 0 0 " + t(PULLED) + " easeInSine", go + " 0 0 " + t(PULLED), t(RELEASE + 0.05) + " 0 0 0 easeInQuad"},
            // out: rocks forward, then down and away; in: the same way back with a fresh one
            new String[]{"magazine", "position", "0.0 0 0 0", "0.42 0 0 0", t(OUT + 0.06) + " 0.2 -1.6 -0.5 easeInSine", "0.8 5 -17 6 easeInSine", "0.98 4 -18 5", "1.3 0.6 -3.4 -0.9 easeOutSine", "1.37 0.3 -2.3 -0.6", in + " 0 0 0 easeInSine"},
            new String[]{"magazine", "rotation", "0.0 0 0 0", "0.38 0 0 0", t(OUT) + " -10 0 0", "0.8 -22 0 20 easeInSine", "0.98 -20 0 18", "1.3 -10 0 2 easeOutSine", "1.37 -8 0 0", in + " 0 0 0 easeInSine"},
            new String[]{"left_arm", "position", "0.0 " + LEFT, "0.16 4 -2.4 -11", "0.34 1.8 -3 -7", "0.42 1.7 -3.1 -7", t(OUT + 0.06) + " 1.9 -4.7 -7.5 easeInSine", "0.8 6.7 -20.1 -1 easeInSine", "0.98 5.7 -21.1 -2", "1.3 2.3 -6.5 -7.9 easeOutSine", "1.37 2 -5.4 -7.6", in + " 1.7 -3.1 -7 easeInSine",
                "1.6 2.2 -3 -7", "1.72 4 -2.4 -11", "1.88 " + LEFT},
            new String[]{"left_arm", "rotation", "0.0 " + LEFT_ROT, "0.34 -62 35 70", "1.55 -62 35 70", "1.88 " + LEFT_ROT},
            // the right hand leaves the grip, hooks the handle and opens when it lets go
            new String[]{"right_arm", "position", "0.0 " + GRIP, "1.66 " + GRIP, "1.84 -4.6 -0.6 -3", "1.96 " + handle, pull + " " + handleBack + " easeInSine", go + " " + handleBack,
                t(RELEASE + 0.08) + " -4.6 1.8 -3 easeOutSine", "2.62 -3.6 -1.6 0", "2.8 " + GRIP},
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "1.66 " + GRIP_ROT, "1.96 -104 -26 0", t(RELEASE + 0.08) + " -104 -26 0", "2.8 " + GRIP_ROT});

        // raised from the hip
        anim("equip", 0.75, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -6 -3 5 easeOutSine", "0.58 1.5 0 0", "0.72 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.2 0.5 0.6 easeOutSine", "0.58 0 -0.3 -0.2", "0.72 0 0 0"},
            new String[]{"charging_handle", "position", "0 0 0"},
            rightRot, rightPos, leftRot, leftPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0], "vss.animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
