import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/**
 * Writes all animations of the Alamo (idle, fire, reload, equip).
 * Usage: java -cp gson.jar GenAlamoAnimations.java src/main/resources/assets/cinder_arms/animations/item/alamo.animation.json
 *
 * Same conventions as tools/vetterli_71/GenAnimations.java. The right hand stays at the grip, the left hand works the gun:
 * break_action rotation x +28 = barrel open; loader position z + = pulled back, x -2.4 = in line with the barrel.
 *
 * Reload timeline (CinderGuns.ALAMO must match: TopLoadConfig, reload cues):
 *   0.00-0.90 break the barrel open, pull the loader back, both stay open; shells into the tube, 0.5 s each, from 0.90 (last one starts at 2.90);
 *   3.40-4.03 push the loader forward, snap the barrel shut, 4.30 back to idle.
 *   Every loop starts and ends in the same pose, so Iron's can skip shells that are not needed.
 */
public class GenAlamoAnimations {
    static final double LOOP_START = 0.9, ROUND = 0.5;
    static final int ROUNDS = 5;
    static final String GRIP = "-0.5 -1 0", GRIP_ROT = "-100 0 0";
    /** Right hand while the gun is turned to the side: forearm lower, clear of the stock. */
    static final String GRIP_VIEW = "-0.5 -1.6 0", GRIP_VIEW_ROT = "-142 -8 0";
    /** Left hand: under the forestock with the barrel closed / open. */
    static final String LEFT = "0 -0.6 -11", LEFT_ROT = "-62.4998 17.4999 90.0001";
    static final String LEFT_OPEN = "0 -2.8 -10.8", LEFT_OPEN_ROT = "-72 17.5 80";
    /** Left hand at the loader (barrel open): home, pulled back, in line with the barrel. */
    static final String LOADER = "4.6 2.7 -2.6", LOADER_BACK = "4.6 3.9 -0.3", OVER_BACK = "2.2 4.5 -0.3", OVER = "2.2 3.3 -2.6";
    static final String LOADER_ROT = "-140 25 0";
    /** Left hand with the next shell, away from the gun / at the rear end of the tube / shell pushed in. */
    static final String HAND = "7 -5 -1", HAND_ROT = "-135 20 0", AT_TUBE = "4.6 3 -2", PUSHED = "3.9 2.4 -4.1", TUBE_ROT = "-138 32 0";
    static final String VIEW = "4 -30 -12", VIEW_POS = "-1.5 2.4 -4";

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

    /** in / out: start of the turn to the side, start of the turn back (0.3 s each); out 0 = hand does not move */
    static void right(List<String[]> l, double in, double out) {
        if (out == 0) { l.add(k("right_arm", "rotation", GRIP_ROT)); l.add(k("right_arm", "position", GRIP)); return; }
        l.add(k("right_arm", "rotation", "0.0 " + GRIP_ROT, t(in) + " " + GRIP_ROT, t(in + 0.25) + " " + GRIP_VIEW_ROT, t(out) + " " + GRIP_VIEW_ROT, t(out + 0.25) + " " + GRIP_ROT));
        l.add(k("right_arm", "position", "0.0 " + GRIP, t(in) + " " + GRIP, t(in + 0.25) + " " + GRIP_VIEW, t(out) + " " + GRIP_VIEW, t(out + 0.25) + " " + GRIP));
    }

    public static void main(String[] a) throws Exception {
        anim("idle", 0, true, List.of(k("right_arm", "rotation", GRIP_ROT), k("right_arm", "position", GRIP),
            k("left_arm", "rotation", LEFT_ROT), k("left_arm", "position", LEFT)));

        // 2 s = 40 ticks fire delay: recoil, break open, the loader feeds the next shell, snap shut
        List<String[]> fire = new ArrayList<>(List.of(
            k("root", "rotation", "0.0 0 0 0", "0.08 -12 1.2 4 easeOutSine", "0.26 2 -0.6 -1.5", "0.4 -1 0 0", "0.62 9 -8 -4", "0.85 " + VIEW, "1.02 1 -30 -13", "1.24 6 -29 -11", "1.4 3 -30 -13", "1.5 5 -29 -12", "1.66 4 -10 -5", "1.8 -5 -2 1 easeInSine", "1.98 0 0 0"),
            k("root", "position", "0.0 0 0 0", "0.08 0 -0.6 6 easeOutSine", "0.26 0 0.15 -0.6", "0.4 0 0 0.2", "0.62 0 -0.6 0", "0.85 " + VIEW_POS, "1.02 -1.5 2.4 -3.6", "1.24 -1.5 2.3 -4.4", "1.5 -1.5 2.3 -4.2", "1.66 0 0.2 0.3", "1.8 0 0.5 0", "1.98 0 0 0"),
            k("break_action", "rotation", "0.0 0 0 0", "0.42 0 0 0", "0.6 31 0 0 easeInSine", "0.7 28 0 0", "1.66 28 0 0", "1.8 0 0 0 easeInSine"),
            k("loader", "position", "0.0 0 0 0", "0.88 0 0 0", "1.02 0 0 2.6 easeInSine", "1.12 -2.4 0.6 2.6", "1.24 -2.4 0.6 0 easeInSine", "1.3 -2.4 0.6 0", "1.4 -1.2 0.4 2.2", "1.48 0 0 1.2", "1.54 0 0 0"),
            k("left_arm", "position", "0.0 " + LEFT, "0.42 " + LEFT, "0.6 " + LEFT_OPEN + " easeInSine", "0.66 " + LEFT_OPEN, "0.76 5 0 -6", "0.86 " + LOADER, "0.88 " + LOADER, "1.02 " + LOADER_BACK + " easeInSine", "1.12 " + OVER_BACK, "1.24 " + OVER + " easeInSine", "1.3 " + OVER, "1.4 3.4 4.2 -0.6", "1.48 4.6 3.3 -1.5", "1.54 " + LOADER, "1.6 4.5 0 -7.5", "1.68 " + LEFT_OPEN, "1.8 " + LEFT + " easeInSine"),
            k("left_arm", "rotation", "0.0 " + LEFT_ROT, "0.42 " + LEFT_ROT, "0.6 " + LEFT_OPEN_ROT + " easeInSine", "0.66 " + LEFT_OPEN_ROT, "0.86 " + LOADER_ROT, "1.54 " + LOADER_ROT, "1.68 " + LEFT_OPEN_ROT, "1.8 " + LEFT_ROT + " easeInSine")));
        right(fire, 0.45, 1.55);
        anim("fire", 2.0, false, fire);

        List<String> pos = new ArrayList<>(List.of("left_arm", "position", "0.0 " + LEFT, "0.18 " + LEFT, "0.36 " + LEFT_OPEN + " easeInSine", "0.42 " + LEFT_OPEN, "0.51 5 0 -6", "0.6 " + LOADER, "0.63 " + LOADER, "0.76 " + LOADER_BACK + " easeInSine", "0.8 " + LOADER_BACK, t(LOOP_START) + " " + HAND));
        List<String> rot = new ArrayList<>(List.of("left_arm", "rotation", "0.0 " + LEFT_ROT, "0.18 " + LEFT_ROT, "0.36 " + LEFT_OPEN_ROT + " easeInSine", "0.42 " + LEFT_OPEN_ROT, "0.6 " + LOADER_ROT, "0.8 " + LOADER_ROT, t(LOOP_START) + " " + HAND_ROT));
        List<String> rr = new ArrayList<>(List.of("root", "rotation", "0.0 0 0 0", "0.16 -3 0 0", "0.38 9 -8 -4", "0.6 " + VIEW, "0.76 1 -30 -13", t(LOOP_START) + " " + VIEW));
        List<String> rp = new ArrayList<>(List.of("root", "position", "0.0 0 0 0", "0.16 0 0.3 0", "0.38 0 -0.6 0", "0.6 " + VIEW_POS, "0.76 -1.5 2.4 -3.6", t(LOOP_START) + " " + VIEW_POS));
        for (int i = 0; i < ROUNDS; i++) {
            double s = LOOP_START + ROUND * i;
            pos.add(t(s + 0.2) + " " + AT_TUBE); pos.add(t(s + 0.31) + " " + PUSHED + " easeInSine"); pos.add(t(s + 0.35) + " " + PUSHED); pos.add(t(s + 0.5) + " " + HAND);
            rot.add(t(s + 0.2) + " " + TUBE_ROT); rot.add(t(s + 0.35) + " " + TUBE_ROT); rot.add(t(s + 0.5) + " " + HAND_ROT);
            rr.add(t(s + 0.2) + " " + VIEW); rr.add(t(s + 0.32) + " 5.5 -28 -11"); rr.add(t(s + 0.5) + " " + VIEW);
            rp.add(t(s + 0.2) + " " + VIEW_POS); rp.add(t(s + 0.32) + " -1.5 2.3 -4.4"); rp.add(t(s + 0.5) + " " + VIEW_POS);
        }
        double e = LOOP_START + ROUND * ROUNDS; // 3.4
        pos.add(t(e + 0.14) + " " + LOADER_BACK); pos.add(t(e + 0.26) + " " + LOADER + " easeInSine"); pos.add(t(e + 0.3) + " " + LOADER); pos.add(t(e + 0.38) + " 4.5 0 -7.5"); pos.add(t(e + 0.47) + " " + LEFT_OPEN); pos.add(t(e + 0.62) + " " + LEFT + " easeInSine");
        rot.add(t(e + 0.14) + " " + LOADER_ROT); rot.add(t(e + 0.3) + " " + LOADER_ROT); rot.add(t(e + 0.47) + " " + LEFT_OPEN_ROT); rot.add(t(e + 0.62) + " " + LEFT_ROT + " easeInSine");
        rr.add(t(e + 0.14) + " " + VIEW); rr.add(t(e + 0.26) + " 6 -28 -11"); rr.add(t(e + 0.47) + " 5 -10 -5"); rr.add(t(e + 0.62) + " -6 -2 1 easeInSine"); rr.add(t(e + 0.86) + " 0 0 0");
        rp.add(t(e + 0.14) + " " + VIEW_POS); rp.add(t(e + 0.26) + " -1.5 2.3 -4.4"); rp.add(t(e + 0.47) + " 0 0.2 0.3"); rp.add(t(e + 0.62) + " 0 0.6 0"); rp.add(t(e + 0.86) + " 0 0 0");
        List<String[]> reload = new ArrayList<>();
        for (List<String> l : List.of(rr, rp, pos, rot)) reload.add(l.toArray(new String[0]));
        reload.add(k("break_action", "rotation", "0.0 0 0 0", "0.18 0 0 0", "0.36 31 0 0 easeInSine", "0.46 28 0 0", t(e + 0.47) + " 28 0 0", t(e + 0.62) + " 0 0 0 easeInSine"));
        reload.add(k("loader", "position", "0.0 0 0 0", "0.63 0 0 0", "0.76 0 0 2.6 easeInSine", t(e + 0.14) + " 0 0 2.6", t(e + 0.26) + " 0 0 0 easeInSine"));
        right(reload, 0.2, e + 0.35);
        anim("reload", e + 0.9, false, reload);

        // raised from the hip with the barrel open, snapped shut on the way
        List<String[]> equip = new ArrayList<>(List.of(
            k("root", "rotation", "0.0 -40 -12 14", "0.4 6 -8 -4 easeOutSine", "0.55 -5 -2 1", "0.8 0 0 0"),
            k("root", "position", "0.0 -1 -13 6", "0.4 0 -0.6 0.4 easeOutSine", "0.55 0 0.6 0", "0.8 0 0 0"),
            k("break_action", "rotation", "0.0 28 0 0", "0.38 28 0 0", "0.52 0 0 0 easeInSine"),
            k("left_arm", "position", "0.0 " + LEFT_OPEN, "0.38 " + LEFT_OPEN, "0.52 " + LEFT + " easeInSine"),
            k("left_arm", "rotation", "0.0 " + LEFT_OPEN_ROT, "0.38 " + LEFT_OPEN_ROT, "0.52 " + LEFT_ROT + " easeInSine")));
        right(equip, 0, 0);
        anim("equip", 0.85, false, equip);

        JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.8.0");
        root.add("animations", ANIMS);
        Files.writeString(Path.of(a[0]), new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
    }
}
