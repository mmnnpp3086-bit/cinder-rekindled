import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Gallup Shotgun (idle, three kinds of shots, reload, equip).
 * Usage: java -cp gson.jar tools/gallup/GenGallupAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm.position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * lever: rotation x -50 = open; hammers: rotation x -35 = cocked, 0 = fallen; cylinder: rotation z +90 = one lever stroke.
 * cartridge: the one in the open chamber at the lower right, rounds: the heads of the other three (moved into the chambers = invisible).
 * Keyframe: time x y z [easing]
 *
 * fire_right: first barrel. fire_left: second barrel, nothing left. fire_lever: second barrel, then two lever strokes, 1.4 s = GallupItem.LEVER_TICKS.
 * Reload (CinderGuns.GALLUP and StagedReload must match): 0.4 s turning the gun, per round 1 s = one lever stroke, then the round goes
 * into the chamber at +0.80 s, 0.5 s back. Every loop starts and ends in the same pose, so Iron's can skip rounds that are not needed.
 * Which hammer is down before the first stroke depends on the magazine: GallupHammerAdjuster.
 */
public class GenGallupAnimations {
    static final double LOOP_START = 0.4, ROUND = 1.0;
    static final int ROUNDS = 4;
    static final double OPEN = 50;
    /** Hand in the finger loop. */
    static final double GX = -0.6, GY = -2.6, GZ = 2.6;
    static final String GRIP = GX + " " + GY + " " + GZ, GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 -0.6 -17", LEFT_ROT = "-62.4998 17.4999 90.0001";
    static final String COCKED = "-35 0 0", OVER = "-48 0 0", DOWN = "0 0 0";

    /** Finger tips when the lever is open by the given angle: they stay in its loop. */
    static String onLever(double deg) {
        double a = Math.toRadians(deg), z = 4.2 + 3.6, y = -4.4 + 1.6;
        double dz = z * Math.cos(a) + y * Math.sin(a) - z, dy = y * Math.cos(a) - z * Math.sin(a) - y;
        return t(GX) + " " + t(GY + dy) + " " + t(GZ + dz);
    }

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
    static String[] arr(String bone, String channel, List<String> keys) {
        List<String> l = new ArrayList<>(List.of(bone, channel)); l.addAll(keys); return l.toArray(new String[0]);
    }
    static List<String> list(String... s) { return new ArrayList<>(List.of(s)); }

    /** One lever stroke from s: open at +0.2, shut at +0.42; the cylinder turns by 90 degrees while the lever opens. */
    static void stroke(double s, double from, List<String> lever, List<String> cylinder, List<String> pos, List<String> rot) {
        lever.add(t(s) + " 0 0 0"); lever.add(t(s + 0.18) + " " + -OPEN + " 0 0"); lever.add(t(s + 0.24) + " " + -OPEN + " 0 0"); lever.add(t(s + 0.42) + " 0 0 0 easeInSine");
        cylinder.add(t(s + 0.05) + " 0 0 " + from); cylinder.add(t(s + 0.2) + " 0 0 " + (from + 90));
        pos.add(t(s) + " " + GRIP); pos.add(t(s + 0.09) + " " + onLever(OPEN / 2) + " easeInSine"); pos.add(t(s + 0.18) + " " + onLever(OPEN) + " easeOutSine");
        pos.add(t(s + 0.24) + " " + onLever(OPEN)); pos.add(t(s + 0.36) + " " + onLever(OPEN / 2) + " easeInSine"); pos.add(t(s + 0.42) + " " + GRIP + " linear");
        rot.add(t(s) + " " + GRIP_ROT); rot.add(t(s + 0.18) + " -82 0 0"); rot.add(t(s + 0.24) + " -82 0 0"); rot.add(t(s + 0.42) + " " + GRIP_ROT + " easeInSine");
    }

    static String[][] recoil(String right, String left) {
        return new String[][]{
            {"root", "rotation", "0.0 0 0 0", "0.07 -9 1 3 easeOutSine", "0.26 2 -0.5 -1", "0.45 0 0 0"},
            {"root", "position", "0.0 0 0 0", "0.07 0 0.4 6 easeOutSine", "0.28 0 -0.2 -0.4", "0.45 0 0 0"},
            {"hammer_right", "rotation", "0.0 " + right, "0.03 " + DOWN + " easeInSine"}, {"hammer_left", "rotation", "0.0 " + left, "0.03 " + (left.equals(COCKED) && right.equals(DOWN) ? DOWN : left) + " easeInSine"},
            {"right_arm", "rotation", GRIP_ROT}, {"right_arm", "position", GRIP}, {"left_arm", "rotation", LEFT_ROT}, {"left_arm", "position", LEFT}};
    }

    public static void main(String[] a) throws Exception {
        String[] leftRot = {"left_arm", "rotation", LEFT_ROT}, leftPos = {"left_arm", "position", LEFT};
        // everything the other animations move has its rest pose here, otherwise GeckoLib would let it glide back (cylinder!)
        anim("idle", 0, true, new String[]{"hammer_right", "rotation", COCKED}, new String[]{"hammer_left", "rotation", COCKED},
            new String[]{"cylinder", "rotation", "0 0 0"}, new String[]{"cartridge", "position", "0 0 0"}, new String[]{"cartridge", "rotation", "0 0 0"},
            new String[]{"rounds", "position", "0 0 0"}, new String[]{"lever", "rotation", "0 0 0"}, new String[]{"slider", "position", "0 0 0"},
            new String[]{"right_arm", "rotation", GRIP_ROT}, new String[]{"right_arm", "position", GRIP}, leftRot, leftPos);

        anim("fire_right", 0.5, false, recoil(COCKED, COCKED));
        anim("fire", 0.5, false, recoil(COCKED, COCKED));
        anim("fire_left", 0.5, false, recoil(DOWN, COCKED));

        // second barrel, then two strokes: 0.24 and 0.76
        double s1 = 0.24, s2 = 0.76;
        List<String> lever = list("0.0 0 0 0"), cyl = list("0.0 0 0 0"), pos = list("0.0 " + GRIP), rot = list("0.0 " + GRIP_ROT);
        stroke(s1, 0, lever, cyl, pos, rot); stroke(s2, 90, lever, cyl, pos, rot);
        anim("fire_lever", 1.4, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.07 -9 1 3 easeOutSine", "0.24 -3 -2 -8", "0.44 -13 -5 -24", "0.52 -12 -5 -22", "0.66 -5 -4 -14 easeInSine", "0.76 -6 -4 -15",
                "0.95 -14 -5 -25", "1.03 -13 -5 -23", "1.18 -2 -2 -8 easeInSine", "1.36 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.07 0 0.4 6 easeOutSine", "0.24 0 0.6 0.4", "0.44 -0.4 2.6 0", "0.66 -0.2 1.6 -0.4 easeInSine", "0.76 -0.2 1.7 0",
                "0.95 -0.4 2.7 0", "1.18 -0.1 0.9 -0.4 easeInSine", "1.36 0 0 0"},
            arr("lever", "rotation", lever), arr("cylinder", "rotation", cyl), arr("right_arm", "position", pos), arr("right_arm", "rotation", rot),
            new String[]{"hammer_right", "rotation", "0.0 " + DOWN, "0.28 " + DOWN, "0.42 " + OVER, "0.5 " + OVER, "0.62 " + COCKED},
            new String[]{"hammer_left", "rotation", "0.0 " + COCKED, "0.03 " + DOWN + " easeInSine", "0.28 " + DOWN, "0.42 " + OVER, "0.5 " + OVER, "0.62 " + COCKED},
            leftRot, leftPos);

        String view = "-8 30 88", viewPos = "-1.4 3 -0.6";
        lever = list("0.0 0 0 0"); cyl = list("0.0 0 0 0"); pos = list("0.0 " + GRIP); rot = list("0.0 " + GRIP_ROT);
        List<String> rr = list("0.0 0 0 0", t(LOOP_START) + " " + view), rp = list("0.0 0 0 0", t(LOOP_START) + " " + viewPos), cp = list("0.0 0 0 0"), cr = list("0.0 0 0 0"),
            sl = list("0.0 0 0 0"), hr = list("0.0 " + COCKED), hl = list("0.0 " + COCKED);
        for (int i = 0; i < ROUNDS; i++) {
            double s = LOOP_START + ROUND * i;
            stroke(s, 0, lever, cyl, pos, rot);
            // turned by a quarter the cylinder looks the same: back to 0 without anybody seeing it, the old cartridge is behind the brass by then
            cyl.add(t(s + 0.44) + " 0 0 90"); cyl.add(t(s + 0.441) + " 0 0 0 linear");
            cp.add(t(s + 0.44) + " 0 0 0"); cp.add(t(s + 0.441) + " 1.4 -1.7 8.9 linear"); cp.add(t(s + 0.54) + " -3.2 -2.6 7"); cp.add(t(s + 0.64) + " -1.7 -0.4 4.2"); cp.add(t(s + 0.7) + " -0.6 -0.1 2.6"); cp.add(t(s + 0.8) + " 0 0 0 easeInSine");
            cr.add(t(s + 0.44) + " 0 0 0"); cr.add(t(s + 0.441) + " 0 25 0 linear"); cr.add(t(s + 0.64) + " 0 22 0"); cr.add(t(s + 0.72) + " 0 8 0"); cr.add(t(s + 0.8) + " 0 0 0");
            // fingers at the head of the cartridge, then back into the loop
            pos.add(t(s + 0.54) + " -5.6 -3.6 0.6"); pos.add(t(s + 0.64) + " -4.1 -1.4 -2.2"); pos.add(t(s + 0.7) + " -3 -1 -3.8"); pos.add(t(s + 0.8) + " -2.4 -0.9 -6 easeInSine");
            pos.add(t(s + 0.86) + " -3.4 -1.6 -4.6"); pos.add(t(s + 1) + " " + GRIP);
            rot.add(t(s + 0.64) + " -98 -30 0"); rot.add(t(s + 0.8) + " -98 -24 0"); rot.add(t(s + 1) + " " + GRIP_ROT);
            sl.add(t(s + 0.56) + " 0 0 0"); sl.add(t(s + 0.64) + " 0 0 1"); sl.add(t(s + 0.82) + " 0 0 1"); sl.add(t(s + 0.9) + " 0 0 0");
            hr.add(t(s + 0.04) + " " + COCKED); hr.add(t(s + 0.18) + " " + OVER); hr.add(t(s + 0.26) + " " + OVER); hr.add(t(s + 0.38) + " " + COCKED);
            rr.add(t(s + 0.18) + " -14 27 80"); rr.add(t(s + 0.42) + " -7 31 89 easeInSine"); rr.add(t(s + 0.7) + " -7 31 90"); rr.add(t(s + 0.81) + " -5.5 28.5 91"); rr.add(t(s + 1) + " " + view);
            rp.add(t(s + 0.18) + " -1.6 3.8 -0.4"); rp.add(t(s + 0.42) + " -1.4 2.8 -0.8 easeInSine"); rp.add(t(s + 0.7) + " -1.4 3 -0.6"); rp.add(t(s + 0.81) + " -1.1 3 -1.1"); rp.add(t(s + 1) + " " + viewPos);
        }
        hl.addAll(hr.subList(1, hr.size()));
        double end = LOOP_START + ROUND * ROUNDS;
        rr.add(t(end + 0.32) + " 1.5 0 0"); rr.add(t(end + 0.46) + " 0 0 0"); rp.add(t(end + 0.32) + " 0 -0.25 0.6"); rp.add(t(end + 0.46) + " 0 0 0");
        anim("reload", end + 0.5, false, arr("root", "rotation", rr), arr("root", "position", rp), arr("lever", "rotation", lever), arr("cylinder", "rotation", cyl),
            arr("cartridge", "position", cp), arr("cartridge", "rotation", cr), arr("slider", "position", sl), arr("hammer_right", "rotation", hr), arr("hammer_left", "rotation", hl),
            arr("right_arm", "position", pos), arr("right_arm", "rotation", rot),
            // the other chambers count as empty while loading
            new String[]{"rounds", "position", "0.0 0 0 0", t(LOOP_START) + " 0 0 0", t(LOOP_START + 0.001) + " 0 0 -1.5 linear", t(end + 0.3) + " 0 0 -1.5", t(end + 0.301) + " 0 0 0 linear"},
            leftRot, leftPos);

        // raised from the hip, lever snapped shut on the way
        anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -10 -6 12 easeOutSine", "0.5 -10 -6 12", "0.68 2 -2 4 easeInSine", "0.92 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.3 0.4 0.6 easeOutSine", "0.5 0.3 0.4 0.6", "0.68 0.1 -0.4 -0.3 easeInSine", "0.92 0 0 0"},
            new String[]{"lever", "rotation", "0.0 " + -OPEN + " 0 0", "0.48 " + -OPEN + " 0 0", "0.68 0 0 0 easeInSine"},
            new String[]{"hammer_right", "rotation", COCKED}, new String[]{"hammer_left", "rotation", COCKED},
            new String[]{"right_arm", "position", "0.0 " + onLever(OPEN), "0.48 " + onLever(OPEN), "0.61 " + onLever(OPEN / 2) + " easeInSine", "0.68 " + GRIP + " linear"},
            new String[]{"right_arm", "rotation", "0.0 -82 0 0", "0.48 -82 0 0", "0.68 " + GRIP_ROT + " easeInSine"},
            leftRot, leftPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0], "gallup.animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
