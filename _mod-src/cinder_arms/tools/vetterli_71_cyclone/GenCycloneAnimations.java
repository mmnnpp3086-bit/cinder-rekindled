import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Vetterli Cyclone (idle, fire, reload, equip).
 * Usage: java -cp gson.jar GenCycloneAnimations.java src/main/resources/assets/cinder_arms/animations/item/vetterli_71_cyclone.animation.json
 *
 * Same conventions as tools/vetterli_71/GenAnimations.java. The bolt does not turn, it slides straight back with the
 * linkage (position z +4.5 = open): by gas pressure after a shot, by hand on the linkage when reloading.
 *
 * Reload timeline (CinderGuns.VETTERLI_71_CYCLONE must match: TopLoadConfig, reload cues):
 *   0.00-0.56 turn the gun and pull the bolt open, it stays open; rounds through the gate, 0.4 s each, from 0.80 (last one starts at 2.00);
 *   2.40-2.83 push the bolt shut, 3.20 back to idle.
 *   Every loop starts and ends in the same pose (HAND, bolt open), so Iron's can skip rounds that are not needed.
 */
public class GenCycloneAnimations {
    static final double LOOP_START = 0.8, ROUND = 0.4;
    static final int ROUNDS = 4;
    static final String HAND = "-5.2 -2.4 -5.6", HAND_ROT = "-100 -30 0";
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    static final String LEFT = "0 0 -16", LEFT_ROT = "-62.4998 17.4999 90.0001";
    /** Fingers on the linkage, bolt closed / open. */
    static final String PULL = "-3.7 1.5 -4.2", PULLED = "-3.7 1.5 0.3", PULL_ROT = "-106 -28 0";

    static final JsonObject ANIMS = new JsonObject();

    static String t(double d) { return new java.math.BigDecimal(d).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    static JsonArray vec(String[] p, int from) {
        JsonArray v = new JsonArray();
        for (int j = from; j < from + 3; j++) v.add(new java.math.BigDecimal(p[j]));
        return v;
    }
    /** keys: bone, channel, then either one constant "x y z" or keyframes "time x y z [easing]" */
    static void anim(String name, double length, boolean loop, List<String[]> keys) {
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
    static String[] k(String... s) { return s; }
    static String[] left(String ch) { return k("left_arm", ch, ch.equals("rotation") ? LEFT_ROT : LEFT); }

    public static void main(String[] a) throws Exception {
        anim("idle", 0, true, List.of(k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP), left("rotation"), left("position")));

        // 0.6 s = 12 ticks fire delay: recoil while the gas pressure works the bolt, the hand stays at the grip
        anim("fire", 0.6, false, List.of(
            k("root", "rotation", "0.0 0 0 0", "0.08 -9 1.2 4 easeOutSine", "0.24 1.5 -0.6 -1.5", "0.38 -1 0.2 0.5", "0.55 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.08 0 -0.6 4.2 easeOutSine", "0.24 0 0.15 -0.5", "0.38 0 -0.05 0.2", "0.55 0 0 0"),
            k("bolt", "position", "0.0 0 0 0", "0.03 0 0 0", "0.11 0 0 4.5 easeOutSine", "0.15 0 0 4.5", "0.26 0 0 0 easeInSine"),
            k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP), left("rotation"), left("position")));

        List<String> pos = new ArrayList<>(List.of("right_arm", "position", "0.0 " + GRIP, "0.14 -3.4 -0.8 -1.8", "0.32 " + PULL, "0.38 " + PULL, "0.56 " + PULLED + " easeInSine", "0.63 -4.2 1.1 -0.3", t(LOOP_START) + " " + HAND));
        List<String> rot = new ArrayList<>(List.of("right_arm", "rotation", "0.0 " + GRIP_ROT, "0.32 " + PULL_ROT, "0.56 " + PULL_ROT, t(LOOP_START) + " " + HAND_ROT));
        List<String> gate = new ArrayList<>(List.of("gate", "position", "0.0 0 0 0", t(LOOP_START) + " 0 0 0"));
        List<String> rr = new ArrayList<>(List.of("root", "rotation", "0.0 0 0 0", "0.3 -12 22 38", "0.4 -12 21 41", "0.57 -7 22 40", "0.8 -12 22 40"));
        List<String> rp = new ArrayList<>(List.of("root", "position", "0.0 0 0 0", "0.3 0.5 2.2 -1", "0.4 0.5 2.3 -1.1", "0.57 0.5 2 -0.1", "0.8 0.5 2.2 -1"));
        for (int i = 0; i < ROUNDS; i++) {
            double s = LOOP_START + ROUND * i;
            pos.add(t(s + 0.17) + " -2.6 0.4 -7.4"); pos.add(t(s + 0.25) + " -1.9 0.5 -7.9 easeInSine"); pos.add(t(s + 0.4) + " " + HAND);
            rot.add(t(s + 0.17) + " -100 -42 0"); rot.add(t(s + 0.25) + " -100 -46 0"); rot.add(t(s + 0.4) + " " + HAND_ROT);
            gate.add(t(s + 0.18) + " 0 0 0"); gate.add(t(s + 0.24) + " 0.3 0 0"); gate.add(t(s + 0.3) + " 0.3 0 0"); gate.add(t(s + 0.34) + " 0 0 0");
            rr.add(t(s + 0.17) + " -12 22 40"); rr.add(t(s + 0.26) + " -11 19.5 42"); rr.add(t(s + 0.4) + " -12 22 40");
            rp.add(t(s + 0.17) + " 0.5 2.2 -1"); rp.add(t(s + 0.26) + " 0.85 2.1 -1.2"); rp.add(t(s + 0.4) + " 0.5 2.2 -1");
        }
        double end = LOOP_START + ROUND * ROUNDS; // 2.4
        pos.add(t(end + 0.2) + " " + PULLED); pos.add(t(end + 0.33) + " " + PULL + " easeInSine"); pos.add(t(end + 0.4) + " " + PULL);
        pos.add(t(end + 0.52) + " -3.4 -0.8 -2"); pos.add(t(end + 0.7) + " " + GRIP);
        rot.add(t(end + 0.2) + " " + PULL_ROT); rot.add(t(end + 0.4) + " " + PULL_ROT); rot.add(t(end + 0.7) + " " + GRIP_ROT);
        rr.add(t(end + 0.2) + " -12 22 40"); rr.add(t(end + 0.33) + " -15 22 41"); rr.add(t(end + 0.45) + " -9 20 35"); rr.add(t(end + 0.7) + " 1.5 0 0"); rr.add(t(end + 0.8) + " 0 0 0");
        rp.add(t(end + 0.2) + " 0.5 2.2 -1"); rp.add(t(end + 0.33) + " 0.5 2.3 -1.8"); rp.add(t(end + 0.45) + " 0.5 1.7 -0.9"); rp.add(t(end + 0.7) + " 0 -0.25 0.6"); rp.add(t(end + 0.8) + " 0 0 0");
        List<String[]> reload = new ArrayList<>();
        for (List<String> l : List.of(rr, rp, gate, pos, rot)) reload.add(l.toArray(new String[0]));
        reload.add(k("bolt", "position", "0.0 0 0 0", "0.38 0 0 0", "0.56 0 0 4.5 easeInSine", t(end + 0.2) + " 0 0 4.5", t(end + 0.33) + " 0 0 0 easeInSine"));
        reload.add(left("rotation")); reload.add(left("position"));
        anim("reload", end + 0.8, false, reload);

        // raised from the hip into the shoulder, bolt pushed shut on the way
        anim("equip", 0.95, false, List.of(
            k("root", "rotation", "0.0 -55 -12 22", "0.42 -8 -8 16 easeOutSine", "0.6 -10 -7 15", "0.7 -3 -4 9", "0.92 0 0 0"),
            k("root", "position", "0.0 -2 -13 6", "0.42 0.4 -0.6 0.4 easeOutSine", "0.6 0.4 0 -0.8", "0.7 0.2 -0.5 -0.2", "0.92 0 0 0"),
            k("bolt", "position", "0.0 0 0 4.5", "0.4 0 0 4.5", "0.58 0 0 0 easeInSine"),
            k("right_arm", "position", "0.0 " + PULLED, "0.4 " + PULLED, "0.58 " + PULL + " easeInSine", "0.64 " + PULL, "0.9 " + GRIP),
            k("right_arm", "rotation", "0.0 " + PULL_ROT, "0.64 " + PULL_ROT, "0.9 " + GRIP_ROT),
            left("rotation"), left("position")));

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
