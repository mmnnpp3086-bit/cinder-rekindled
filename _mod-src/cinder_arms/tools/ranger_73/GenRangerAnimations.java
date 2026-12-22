import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Ranger and the Frontier (idle, fire with the lever cycle, reload, equip).
 * Usage: java -cp gson.jar tools/ranger_73/GenRangerAnimations.java src/main/resources/assets/cinder_arms/animations/item
 *
 * right_arm.position is the finger tip in model units (x negative = right side of the gun, z negative = muzzle).
 * lever: rotation x -55 = open; hammer: rotation x -30 = cocked, 0 = down; bolt: position z +1.9 = open; carrier: position y +0.7 = lifted.
 * Keyframe: time x y z [easing]
 *
 * Reload timeline (CinderGuns.winchester must match): turn the gun until 0.60, 0.4 s per round through the gate, 0.5 s back.
 * Every loop starts and ends in the same pose, round hidden inside the frame, so Iron's can skip rounds that are not needed.
 */
public class GenRangerAnimations {
    static final double LOOP_START = 0.6, ROUND = 0.4;
    static final double GX = -0.6, GY = -1.9, GZ = 1.4;
    static final String HAND = "-5.2 -2.4 -2.2", HAND_ROT = "-100 -30 0";
    static final String GRIP = GX + " " + GY + " " + GZ, GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 -0.4 -14", LEFT_ROT = "-62.4998 17.4999 90.0001";
    static final String COCKED = "-30 0 0";

    /** Finger tips when the lever is open by the given angle: they stay in its loop. */
    static String onLever(double deg) {
        double a = Math.toRadians(deg), z = 1.9 + 2.1, y = -3.3 + 1.15;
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
    static String[] cat(String[] a, java.util.List<String> b) {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.List.of(a)); l.addAll(b); return l.toArray(new String[0]);
    }

    public static void main(String[] a) throws Exception {
        write(a[0], "ranger_73", 16);
        write(a[0], "frontier_73c", 8);
    }

    static void write(String dir, String name, int rounds) throws Exception {
        for (String k : List.copyOf(ANIMS.keySet())) ANIMS.remove(k);
        String[] leftRot = {"left_arm", "rotation", LEFT_ROT}, leftPos = {"left_arm", "position", LEFT};
        anim("idle", 0, true, new String[]{"hammer", "rotation", COCKED},
            new String[]{"right_arm", "rotation", GRIP_ROT}, new String[]{"right_arm", "position", GRIP}, leftRot, leftPos);

        // 1.2 s = 24 ticks fire delay: recoil, then the lever is thrown open and shut once
        anim("fire", 1.2, false,
            new String[]{"root", "rotation", "0.0 0 0 0", "0.08 -9 1 4 easeOutSine", "0.28 -4 -2 -12", "0.48 -16 -6 -34", "0.58 -16 -6 -34", "0.78 -3 -3 -16 easeInSine", "0.9 -2 -1 -5", "1.12 0 0 0"},
            new String[]{"root", "position", "0.0 0 0 0", "0.08 0 -0.7 4 easeOutSine", "0.28 0 0.6 0.4", "0.48 -0.4 2.8 0", "0.58 -0.4 2.8 0", "0.78 -0.2 1 -0.4 easeInSine", "1.12 0 0 0"},
            new String[]{"lever", "rotation", "0.0 0 0 0", "0.28 0 0 0", "0.48 -55 0 0", "0.58 -55 0 0", "0.78 0 0 0 easeInSine"},
            new String[]{"hammer", "rotation", "0.0 " + COCKED, "0.03 0 0 0 easeInSine", "0.34 0 0 0", "0.46 -48 0 0", "0.62 -48 0 0", "0.72 " + COCKED},
            new String[]{"bolt", "position", "0.0 0 0 0", "0.3 0 0 0", "0.48 0 0 1.9", "0.58 0 0 1.9", "0.76 0 0 0 easeInSine"},
            new String[]{"carrier", "position", "0.0 0 0 0", "0.4 0 0 0", "0.5 0 0.7 0", "0.6 0 0.7 0", "0.7 0 0 0"},
            new String[]{"right_arm", "position", "0.0 " + GRIP, "0.28 " + GRIP, "0.38 " + onLever(27.5) + " easeInSine", "0.48 " + onLever(55) + " easeOutSine", "0.58 " + onLever(55),
                "0.71 " + onLever(27.5) + " easeInSine", "0.78 " + GRIP + " linear"},
            new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, "0.28 " + GRIP_ROT, "0.48 -84 0 0", "0.58 -84 0 0", "0.78 " + GRIP_ROT + " easeInSine"},
            leftRot, leftPos);

        List<String> pos = new ArrayList<>(), rot = new ArrayList<>(), gate = new ArrayList<>(), rr = new ArrayList<>(), rp = new ArrayList<>(),
            cp = new ArrayList<>(), cr = new ArrayList<>();
        for (int i = 0; i < rounds; i++) {
            double s = LOOP_START + ROUND * i;
            pos.add(t(s + 0.17) + " -2.7 0.2 -2.7"); pos.add(t(s + 0.26) + " -1.8 0.3 -3.9 easeInSine"); pos.add(t(s + 0.4) + " " + HAND);
            rot.add(t(s + 0.17) + " -100 -42 0"); rot.add(t(s + 0.26) + " -100 -46 0"); rot.add(t(s + 0.4) + " " + HAND_ROT);
            gate.add(t(s + 0.17) + " 0 0 0"); gate.add(t(s + 0.22) + " 0.25 0 0"); gate.add(t(s + 0.29) + " 0.25 0 0"); gate.add(t(s + 0.33) + " 0 0 0");
            cp.add(t(s) + " 0 0 0"); cp.add(t(s + 0.001) + " -5.2 -2.6 0.2 linear"); cp.add(t(s + 0.17) + " -2.3 0 -0.6"); cp.add(t(s + 0.26) + " 0 0 -1.2 easeInSine"); cp.add(t(s + 0.27) + " 0 0 0 linear");
            cr.add(t(s) + " 0 0 0"); cr.add(t(s + 0.001) + " 0 -25 0 linear"); cr.add(t(s + 0.17) + " 0 -25 0"); cr.add(t(s + 0.26) + " 0 0 0"); 
            rr.add(t(s + 0.17) + " -12 22 40"); rr.add(t(s + 0.27) + " -11 19.5 42"); rr.add(t(s + 0.4) + " -12 22 40");
            rp.add(t(s + 0.17) + " 0.5 2.2 -1"); rp.add(t(s + 0.27) + " 0.85 2.1 -1.3"); rp.add(t(s + 0.4) + " 0.5 2.2 -1");
        }
        double end = LOOP_START + ROUND * rounds;
        pos.add(t(end + 0.3) + " " + GRIP); rot.add(t(end + 0.3) + " " + GRIP_ROT);
        rr.add(t(end + 0.3) + " 1.5 0 0"); rr.add(t(end + 0.45) + " 0 0 0"); rp.add(t(end + 0.3) + " 0 -0.25 0.6"); rp.add(t(end + 0.45) + " 0 0 0");
        anim("reload", end + 0.5, false,
            cat(new String[]{"root", "rotation", "0.0 0 0 0", "0.35 -13 23 42", t(LOOP_START) + " -12 22 40"}, rr),
            cat(new String[]{"root", "position", "0.0 0 0 0", "0.35 0.5 2.4 -1", t(LOOP_START) + " 0.5 2.2 -1"}, rp),
            cat(new String[]{"gate", "position", "0.0 0 0 0"}, gate),
            cat(new String[]{"cartridge", "position", "0.0 0 0 0"}, cp),
            cat(new String[]{"cartridge", "rotation", "0.0 0 0 0"}, cr),
            cat(new String[]{"right_arm", "position", "0.0 " + GRIP, "0.15 -3 -2.4 1", t(LOOP_START) + " " + HAND}, pos),
            cat(new String[]{"right_arm", "rotation", "0.0 " + GRIP_ROT, t(LOOP_START) + " " + HAND_ROT}, rot),
            new String[]{"hammer", "rotation", COCKED}, leftRot, leftPos);

        // raised from the hip, lever snapped shut on the way
        anim("equip", 0.95, false,
            new String[]{"root", "rotation", "0.0 -55 -12 22", "0.42 -10 -6 12 easeOutSine", "0.5 -10 -6 12", "0.68 2 -2 4 easeInSine", "0.92 0 0 0"},
            new String[]{"root", "position", "0.0 -2 -13 6", "0.42 0.3 0.4 0.6 easeOutSine", "0.5 0.3 0.4 0.6", "0.68 0.1 -0.4 -0.3 easeInSine", "0.92 0 0 0"},
            new String[]{"lever", "rotation", "0.0 -55 0 0", "0.48 -55 0 0", "0.68 0 0 0 easeInSine"},
            new String[]{"bolt", "position", "0.0 0 0 1.9", "0.48 0 0 1.9", "0.66 0 0 0 easeInSine"},
            new String[]{"carrier", "position", "0.0 0 0.7 0", "0.5 0 0.7 0", "0.6 0 0 0"},
            new String[]{"hammer", "rotation", "0.0 -48 0 0", "0.52 -48 0 0", "0.62 " + COCKED},
            new String[]{"right_arm", "position", "0.0 " + onLever(55), "0.48 " + onLever(55), "0.61 " + onLever(27.5) + " easeInSine", "0.68 " + GRIP + " linear"},
            new String[]{"right_arm", "rotation", "0.0 -84 0 0", "0.48 -84 0 0", "0.68 " + GRIP_ROT + " easeInSine"},
            leftRot, leftPos);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(dir, name + ".animation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
